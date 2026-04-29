package vmmanager;

import vmsimulation.BackingStore;
import vmsimulation.BitwiseToolbox;
import vmsimulation.MainMemory;
import vmsimulation.MemoryException;

import java.math.BigInteger;
import java.util.ArrayList;

public class VirtualMemoryManagerV1 {

    MainMemory memory;    // The main memory
    BackingStore disk;    // The disk
    Integer pageSize;    // Page size

    int numBitsToAddress;   // bits needed for the full logical address (= log2(disk size))
    int numBitsForOffset;   // bits for the page offset (= log2(pageSize))
    int numBitsForPage;     // bits for the page number
    int numPages;           // total pages on disk
    int numFrames;          // total frames in RAM
    int nextFreeFrame;      // next available frame index

    // Page table: index = page number, value = MemoryState for that page
    ArrayList<MemoryState> pageTable;

    int pageFaultCount;
    int transferedByteCount;

    // log2(): Convenient function to compute the log2 of an integer;
    private int log2(int x) {
        return (int) (Math.log(x) / Math.log(2));
    }

    // Constructor
    public VirtualMemoryManagerV1(MainMemory memory,
                                  BackingStore disk,
                                  Integer pageSize) throws MemoryException {
        this.memory   = memory;
        this.disk     = disk;
        this.pageSize = pageSize;

        numBitsToAddress  = log2(disk.size());
        numBitsForOffset  = log2(pageSize);
        numBitsForPage    = numBitsToAddress - numBitsForOffset;
        numPages          = disk.size()  / pageSize;
        numFrames         = memory.size() / pageSize;
        nextFreeFrame     = 0;
        pageFaultCount    = 0;
        transferedByteCount = 0;

        // Initialize page table: one MemoryState per page, none loaded
        pageTable = new ArrayList<>();
        for (int i = 0; i < numPages; i++) {
            MemoryState ms = new MemoryState();
            ms.setLoadedState(false);
            ms.setFrameNum(null);
            pageTable.add(ms);
        }
    }

    // Returns the MemoryState for a given page, loading it if necessary (page fault)
    private MemoryState managePageTable(int pageNumber) throws MemoryException {
        MemoryState ms = pageTable.get(pageNumber);
        if (!ms.getLoadedState()) {
            // PAGE FAULT: load page from disk into next free frame
            int frame = nextFreeFrame++;
            System.out.println("Bringing page " + pageNumber + " into frame " + frame);
            byte[] data = disk.readPage(pageNumber);
            for (int i = 0; i < pageSize; i++) {
                memory.writeByte(frame * pageSize + i, data[i]);
            }
            ms.setFrameNum(frame);
            ms.setLoadedState(true);
            pageFaultCount++;
            transferedByteCount += pageSize;
        } else {
            System.out.println("Page " + pageNumber + " is in memory");
        }
        return ms;
    }

    // Method to write a byte to memory given a virtual address
    public void writeByte(Integer fourByteBinaryString, Byte value) throws MemoryException {
        int address    = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        int pageNum    = BitwiseToolbox.extractBits(address, numBitsForOffset, numBitsToAddress - 1);
        int offset     = BitwiseToolbox.extractBits(address, 0, numBitsForOffset - 1);

        MemoryState ms = managePageTable(pageNum);
        int physAddr   = ms.getFrameNum() * pageSize + offset;

        int numBitsPhys = log2(memory.size());
        System.out.println("RAM: @" + BitwiseToolbox.getBitString(physAddr, numBitsPhys - 1) + " <-- " + value);
        memory.writeByte(physAddr, value);
    }

    // Method to read a byte from memory given a virtual address
    public Byte readByte(Integer fourByteBinaryString) throws MemoryException {
        int address    = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        int pageNum    = BitwiseToolbox.extractBits(address, numBitsForOffset, numBitsToAddress - 1);
        int offset     = BitwiseToolbox.extractBits(address, 0, numBitsForOffset - 1);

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
                transferedByteCount += pageSize;
            }
        }
    }

    public int getPageFaultCount() {
        return pageFaultCount;
    }

    public int getTransferedByteCount() {
        return transferedByteCount;
    }
}

// MemoryState: represents one entry in the page table
class MemoryState {
    private boolean pageLoaded = false;
    private Integer frameNum;
    private int displacement;

    public boolean getLoadedState() {
        return pageLoaded;
    }

    public void setLoadedState(boolean loaded) {
        pageLoaded = loaded;
    }

    public void setFrameNum(Integer frameNum) {
        this.frameNum = frameNum;
    }

    public Integer getFrameNum() {
        return frameNum;
    }

    public void clearState() {
        pageLoaded = false;
    }

    public void setDisplacement(int disp) {
        displacement = disp;
    }

    public int getDisplacement() {
        return displacement;
    }
}
