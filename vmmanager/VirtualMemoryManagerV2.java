package vmmanager;

import vmsimulation.BackingStore;
import vmsimulation.BitwiseToolbox;
import vmsimulation.MainMemory;
import vmsimulation.MemoryException;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Queue;

public class VirtualMemoryManagerV2 {

    MainMemory memory;    // The main memory
    BackingStore disk;    // The disk
    Integer pageSize;    // Page size

    int numBitsToAddress;
    int numBitsForOffset;
    int numBitsForPage;
    int numPages;
    int numFrames;

    // Page table: index = page number
    ArrayList<MemoryState> pageTable;

    // Free frames pool
    Queue<Integer> freeFrames;
    // FIFO queue of page numbers in load order (front = oldest)
    Queue<Integer> fifoQueue;
    // frame -> which page is currently there
    int[] frameToPage;

    int pageFaultCount;
    int transferedByteCount;

    // log2(): Convenient function to compute the log2 of an integer;
    private int log2(int x) {
        return (int) (Math.log(x) / Math.log(2));
    }

    // Constructor
    public VirtualMemoryManagerV2(MainMemory memory,
                                  BackingStore disk,
                                  Integer pageSize) throws MemoryException {
        this.memory   = memory;
        this.disk     = disk;
        this.pageSize = pageSize;

        numBitsToAddress    = log2(disk.size());
        numBitsForOffset    = log2(pageSize);
        numBitsForPage      = numBitsToAddress - numBitsForOffset;
        numPages            = disk.size()   / pageSize;
        numFrames           = memory.size() / pageSize;
        pageFaultCount      = 0;
        transferedByteCount = 0;

        pageTable   = new ArrayList<>();
        freeFrames  = new LinkedList<>();
        fifoQueue   = new LinkedList<>();
        frameToPage = new int[numFrames];

        for (int i = 0; i < numPages; i++) {
            MemoryState ms = new MemoryState();
            ms.setLoadedState(false);
            ms.setFrameNum(null);
            pageTable.add(ms);
        }
        for (int i = 0; i < numFrames; i++) {
            freeFrames.add(i);
            frameToPage[i] = -1;
        }
    }

    // Evict the oldest page (FIFO), always write back to disk
    private int evictPage() throws MemoryException {
        int victimPage  = fifoQueue.poll();
        int victimFrame = pageTable.get(victimPage).getFrameNum();
        System.out.println("Evicting page " + victimPage);

        byte[] data = new byte[pageSize];
        for (int i = 0; i < pageSize; i++) {
            data[i] = memory.readByte(victimFrame * pageSize + i);
        }
        disk.writePage(victimPage, data);
        ramToDiskTransferAccumulatedBytes();

        pageTable.get(victimPage).setLoadedState(false);
        pageTable.get(victimPage).setFrameNum(null);
        frameToPage[victimFrame] = -1;
        return victimFrame;
    }

    // Manage page table: handle page fault or hit
    private MemoryState managePageTable(int pageNumber) throws MemoryException {
        MemoryState ms = pageTable.get(pageNumber);
        if (!ms.getLoadedState()) {
            // PAGE FAULT
            int frame;
            if (!freeFrames.isEmpty()) {
                frame = freeFrames.poll();
            } else {
                frame = evictPage();
            }
            System.out.println("Bringing page " + pageNumber + " into frame " + frame);
            byte[] data = disk.readPage(pageNumber);
            for (int i = 0; i < pageSize; i++) {
                memory.writeByte(frame * pageSize + i, data[i]);
            }
            ms.setFrameNum(frame);
            ms.setLoadedState(true);
            frameToPage[frame] = pageNumber;
            fifoQueue.add(pageNumber);
            increaseFaultNum();
            transferedByteCount += pageSize;
        } else {
            System.out.println("Page " + pageNumber + " is in memory");
        }
        return ms;
    }

    // Method to write a byte to memory given a virtual address
    public void writeByte(Integer fourByteBinaryString, Byte value) throws MemoryException {
        int address  = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        int pageNum  = BitwiseToolbox.extractBits(address, numBitsForOffset, numBitsToAddress - 1);
        int offset   = BitwiseToolbox.extractBits(address, 0, numBitsForOffset - 1);

        MemoryState ms = managePageTable(pageNum);
        int physAddr   = ms.getFrameNum() * pageSize + offset;

        int numBitsPhys = log2(memory.size());
        System.out.println("RAM: @" + BitwiseToolbox.getBitString(physAddr, numBitsPhys - 1) + " <-- " + value);
        memory.writeByte(physAddr, value);
    }

    // Method to read a byte from memory given a virtual address
    public Byte readByte(Integer fourByteBinaryString) throws MemoryException {
        int address  = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        int pageNum  = BitwiseToolbox.extractBits(address, numBitsForOffset, numBitsToAddress - 1);
        int offset   = BitwiseToolbox.extractBits(address, 0, numBitsForOffset - 1);

        MemoryState ms = managePageTable(pageNum);
        int physAddr   = ms.getFrameNum() * pageSize + offset;

        int numBitsPhys = log2(memory.size());
        byte valInAddr  = memory.readByte(physAddr);
        System.out.println("RAM: @" + BitwiseToolbox.getBitString(physAddr, numBitsPhys - 1) + " --> " + valInAddr);
        return valInAddr;
    }

    // Method to print all memory content
    public void printMemoryContent() throws MemoryException {
        int numBitsPhys = log2(memory.size());
        for (int i = 0; i < memory.size(); i++) {
            System.out.println(BitwiseToolbox.getBitString(i, numBitsPhys - 1) + ": " + memory.readByte(i));
        }
    }

    // Method to print all disk content
    public void printDiskContent() throws MemoryException {
        for (int p = 0; p < numPages; p++) {
            byte[] page = disk.readPage(p);
            StringBuilder sb = new StringBuilder("PAGE " + p + ": ");
            for (int i = 0; i < page.length; i++) {
                sb.append(page[i]);
                if (i < page.length - 1) sb.append(",");
            }
            System.out.println(sb);
        }
    }

    // Method to write back all pages to disk
    public void writeBackAllPagesToDisk() throws MemoryException {
        for (int p = 0; p < numPages; p++) {
            MemoryState ms = pageTable.get(p);
            if (ms.getLoadedState()) {
                int frame = ms.getFrameNum();
                byte[] data = new byte[pageSize];
                for (int i = 0; i < pageSize; i++) {
                    data[i] = memory.readByte(frame * pageSize + i);
                }
                disk.writePage(p, data);
                ramToDiskTransferAccumulatedBytes();
            }
        }
    }

    public int getPageFaultCount() {
        return pageFaultCount;
    }

    public int getTransferedByteCount() {
        return transferedByteCount;
    }

    // Accumulates bytes transferred when writing a page from RAM to disk
    public void ramToDiskTransferAccumulatedBytes() {
        transferedByteCount += pageSize;
    }

    public void increaseFaultNum() {
        pageFaultCount++;
    }
}
