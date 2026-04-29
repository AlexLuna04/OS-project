package vmmanager;

import vmsimulation.BackingStore;
import vmsimulation.BitwiseToolbox;
import vmsimulation.MainMemory;
import vmsimulation.MemoryException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.Queue;

public class VirtualMemoryManagerV4 {

    MainMemory memory;    // The main memory
    BackingStore disk;    // The disk
    Integer pageSize;    // Page size

    int numBitsToAddress;
    int numBitsForOffset;
    int numBitsForPage;
    int numPages;
    int numFrames;

    ArrayList<MemoryState> pageTable;
    boolean[] dirtyBit;

    Queue<Integer> freeFrames;
    int[] frameToPage;

    // LRU tracking: first element = LRU (evict next), last = MRU (most recent)
    LinkedHashSet<Integer> lruOrder;

    int pageFaultCount;
    int transferedByteCount;

    private int log2(int x) {
        return (int) (Math.log(x) / Math.log(2));
    }

    // Constructor
    public VirtualMemoryManagerV4(MainMemory memory,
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
        dirtyBit    = new boolean[numPages];
        freeFrames  = new LinkedList<>();
        frameToPage = new int[numFrames];
        lruOrder    = new LinkedHashSet<>();

        for (int i = 0; i < numPages; i++) {
            MemoryState ms = new MemoryState();
            ms.setLoadedState(false);
            ms.setFrameNum(null);
            pageTable.add(ms);
            dirtyBit[i] = false;
        }
        for (int i = 0; i < numFrames; i++) {
            freeFrames.add(i);
            frameToPage[i] = -1;
        }
    }

    // Move page to MRU position on every access
    private void touchPage(int pageNum) {
        lruOrder.remove(pageNum);
        lruOrder.add(pageNum);
    }

    // Evict LRU page; only write back if dirty
    private int evictPage() throws MemoryException {
        int victimPage  = lruOrder.iterator().next();   // LRU = first element
        lruOrder.remove(victimPage);
        int victimFrame = pageTable.get(victimPage).getFrameNum();

        if (dirtyBit[victimPage]) {
            System.out.println("Evicting page " + victimPage);
            byte[] data = new byte[pageSize];
            for (int i = 0; i < pageSize; i++) {
                data[i] = memory.readByte(victimFrame * pageSize + i);
            }
            disk.writePage(victimPage, data);
            ramToDiskTransferAccumulatedBytes();
        } else {
            System.out.println("Evicting page " + victimPage + " (NOT DIRTY)");
        }

        pageTable.get(victimPage).setLoadedState(false);
        pageTable.get(victimPage).setFrameNum(null);
        dirtyBit[victimPage]     = false;
        frameToPage[victimFrame] = -1;
        return victimFrame;
    }

    private MemoryState managePageTable(int pageNumber) throws MemoryException {
        MemoryState ms = pageTable.get(pageNumber);
        if (!ms.getLoadedState()) {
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
            dirtyBit[pageNumber] = false;
            frameToPage[frame]   = pageNumber;
            lruOrder.add(pageNumber);   // newly loaded = MRU
            increaseFaultNum();
            transferedByteCount += pageSize;
        } else {
            System.out.println("Page " + pageNumber + " is in memory");
            touchPage(pageNumber);      // update LRU on hit
        }
        return ms;
    }

    // Method to write a byte to memory given a virtual address
    public void writeByte(Integer fourByteBinaryString, Byte value) throws MemoryException {
        int address  = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        int pageNum  = BitwiseToolbox.extractBits(address, numBitsForOffset, numBitsToAddress - 1);
        int offset   = BitwiseToolbox.extractBits(address, 0, numBitsForOffset - 1);

        MemoryState ms = managePageTable(pageNum);
        dirtyBit[pageNum] = true;
        int physAddr = ms.getFrameNum() * pageSize + offset;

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

    // Method to write back all pages to disk (only dirty ones)
    public void writeBackAllPagesToDisk() throws MemoryException {
        for (int p = 0; p < numPages; p++) {
            MemoryState ms = pageTable.get(p);
            if (ms.getLoadedState() && dirtyBit[p]) {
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

    public void ramToDiskTransferAccumulatedBytes() {
        transferedByteCount += pageSize;
    }

    public void increaseFaultNum() {
        pageFaultCount++;
    }
}
