README - Final Project: Virtual Memory Manager Simulation
==========================================================

Group Members & Contributions
------------------------------

Alex Luna:
  - Implemented VirtualMemoryManagerV0: physical address translation using
    BitwiseToolbox.extractBits() to extract the low n bits from the 32-bit
    address, and the printMemoryContent() method that displays all RAM
    locations in binary with their byte values.
  - Implemented VirtualMemoryManagerV1: designed the page table structure
    using the MemoryState class, implemented virtual-to-physical address
    translation (page number + offset extraction), and the page fault handler
    that loads pages from disk into free frames. Also implemented
    writeBackAllPagesToDisk(), printDiskContent(), and the page fault and
    byte transfer counters.
  - Implemented VirtualMemoryManagerV2: extended V1 with FIFO page replacement.
    Designed the free frame pool (Queue), the FIFO eviction queue, and the
    evictPage() logic that always writes the victim page back to disk before
    replacing it. Also implemented ramToDiskTransferAccumulatedBytes() and
    increaseFaultNum() helper methods.

Carlos Flores:
  - Implemented VirtualMemoryManagerV3: extended V2 by adding a dirty bit
    per page table entry. Modified the eviction logic so that clean pages
    (never written while in RAM) are discarded without a disk write-back,
    printing "(NOT DIRTY)" in those cases. Modified writeBackAllPagesToDisk()
    to skip clean pages, reducing unnecessary disk I/O.
  - Implemented VirtualMemoryManagerV4: replaced the FIFO replacement policy
    with LRU using a LinkedHashSet ordered by access time. On every cache hit
    the accessed page is moved to the MRU position (tail), so the LRU page
    is always at the head and evicted first. Dirty bit logic carried over
    from V3 unchanged.
  - Performed integration testing across all versions using diff against the
    professor-provided output samples (q0 through q4, 6 samples each),
    verifying byte-perfect output for all 30 test cases.

Implementation Notes
--------------------

V0 - Physical Addresses Only:
  Extracts the low n bits from the 32-bit address (n = log2(RAM size)) using
  BitwiseToolbox.extractBits(). Reads/writes directly to MainMemory.

V1 - Virtual Address Translation (RAM == Disk):
  Page table implemented as an ArrayList of MemoryState objects, one per page.
  On page fault, the page is loaded from disk into the next free frame.
  Since RAM >= disk, no eviction is ever needed. Tracks page faults and
  bytes transferred.

V2 - FIFO Page Replacement (RAM can be smaller than Disk):
  Adds a free frame pool and a FIFO queue tracking load order. When all frames
  are occupied and a new page is needed, the page loaded longest ago is evicted
  and always written back to disk (no dirty bit yet).

V3 - FIFO + Dirty Bit:
  Each page table entry gains a dirty bit, set to true only on write operations.
  On eviction, dirty pages are written back to disk; clean pages are silently
  discarded. writeBackAllPagesToDisk() also skips clean pages.

V4 - LRU + Dirty Bit:
  Replaces FIFO with true LRU using a LinkedHashSet. Every access (read or
  write, hit or miss) moves the page to the MRU position. Eviction always
  removes the LRU page (head of the set). Dirty bit logic identical to V3.

How to Compile and Run
-----------------------
  javac -cp vmsimulation.jar vmmanager/*.java
  jar -xf vmsimulation.jar

  java vmsimulation/Simulator V0 16 5 0
  java vmsimulation/Simulator V1 32 32 4 4 1
  java vmsimulation/Simulator V2 8 32 4 4 1 0
  java vmsimulation/Simulator V3 8 32 4 4 3 0
  java vmsimulation/Simulator V4 8 32 4 4 3 0

How to Verify Output Against Professor Samples
-----------------------------------------------
  Place the q*_outputsample_*.txt files in the final-project folder, then:

  java vmsimulation/Simulator V0 16 20 0 > my_output.txt
  diff my_output.txt q0_outputsample_1.txt

  If diff prints nothing, the output is correct.
  Repeat for all 6 samples per version (V0 through V4).
