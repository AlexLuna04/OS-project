package vmmanager;

import vmsimulation.BitwiseToolbox;
import vmsimulation.MainMemory;
import vmsimulation.MemoryException;

public class VirtualMemoryManagerV0 {

    MainMemory memory;
    int numBitsToAddress;

    // log2(): Convenient function to compute the log2 of an integer
    private int log2(int x) {
        return (int) (Math.log(x) / Math.log(2));
    }

    boolean memContentFlag = true;

    // Constructor
    public VirtualMemoryManagerV0(MainMemory memory) throws MemoryException {
        this.memory = memory;
        this.numBitsToAddress = log2(memory.size());
    }

    // Method to write a byte to memory given a physical address
    public void writeByte(Integer fourByteBinaryString, Byte value) throws MemoryException {
        int address = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        String addrBits = BitwiseToolbox.getBitString(address, numBitsToAddress - 1);
        System.out.println("RAM write: @" + addrBits + " <-- " + value);
        memory.writeByte(address, value);
    }

    // Method to read a byte from memory given a physical address
    public Byte readByte(Integer fourByteBinaryString) throws MemoryException {
        int address = BitwiseToolbox.extractBits(fourByteBinaryString, 0, numBitsToAddress - 1);
        String addrBits = BitwiseToolbox.getBitString(address, numBitsToAddress - 1);
        byte valInAddr = memory.readByte(address);
        System.out.println("RAM read: @" + addrBits + " --> " + valInAddr);
        return valInAddr;
    }

    // Method to print all memory content
    public void printMemoryContent() throws MemoryException {
        for (int i = 0; i < memory.size(); i++) {
            String addrBits = BitwiseToolbox.getBitString(i, numBitsToAddress - 1);
            System.out.println(addrBits + ": " + memory.readByte(i));
        }
    }
}
