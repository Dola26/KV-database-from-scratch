package com.dola.database;

import java.io.*;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class SimpleStorage {
    private String filename;
    private PrintWriter writer;

    private int currentLineNumber = 0;        // Track current line in log
    private int checkpointLineNumber = 0;     // Last checkpointed line
    private int operationsSinceCheckpoint = 0; // Trigger checkpoint
    private static final int CHECKPOINT_THRESHOLD = 5;
    private HashMap<String, String> index; // Declared but never populated!
    private static final int COMPACTION_THRESHOLD = 30;
    private int totalOperations = 0; // Track total ops for compaction
    private ReadWriteLock lock;
    private Lock readLock;
    private Lock writeLock;

    public SimpleStorage(String filename) throws IOException {
        this.filename = filename;
        this.writer = new PrintWriter(new FileWriter(filename, true));
        this.index = new HashMap<>();
        this.lock = new ReentrantReadWriteLock();
        this.readLock = lock.readLock();
        this.writeLock = lock.writeLock();
        loadCheckpoint();
        replayLog();
    }

    public void put(String key, String value) {
        writeLock.lock();
        try {
            writer.println("PUT," + key + "," + value);
            writer.flush();
            index.put(key, value);
            operationsSinceCheckpoint++;
            totalOperations++;
            if (operationsSinceCheckpoint == CHECKPOINT_THRESHOLD) {
                checkpoint();
                operationsSinceCheckpoint = 0;
            }
        } finally {
            writeLock.unlock();
        }
    }

    public void delete(String key) {
        writeLock.lock();
        try {
            writer.println("DELETE," + key);
            writer.flush();
            index.remove(key);
            operationsSinceCheckpoint++;
            totalOperations++;
            if (operationsSinceCheckpoint == CHECKPOINT_THRESHOLD) {
                checkpoint();
                operationsSinceCheckpoint = 0;
            }
        } finally {
            writeLock.unlock();
        }
    }
//https://placehold.co/800x600/orange/white?text=Emily's+Photo
    private void checkpoint() {

        try {
            if (totalOperations % COMPACTION_THRESHOLD == 0) {
                compact();
                totalOperations = 0; // Reset after compact
            } else {
                countLines(); // Only count lines if not compacting
            }
            ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream("checkpoint.dat"));
            out.writeInt(currentLineNumber);
            out.writeObject(index);
            out.close();
            checkpointLineNumber = currentLineNumber;

            System.out.println("Checkpoint created at line " + currentLineNumber);

        } catch (IOException e) {
            System.err.println("Checkpoint failed: " + e.getMessage());
        }

    }

    private void countLines() throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(filename));
        int count = 0;
        while (reader.readLine() != null) {
            count++;
        }
        reader.close();
        currentLineNumber = count;
    }

    public void close() throws IOException {
        writeLock.lock();  // Need to add this!
        try {
            checkpoint();  // Final checkpoint
            writer.close();
        } finally {
            writeLock.unlock();
        }
    }

    public String get(String key) throws IOException {
        readLock.lock();
        try {
            return index.get(key);
        } finally {
            readLock.unlock();
        }
    }

    private void loadCheckpoint() {
        try {
            ObjectInputStream in = new ObjectInputStream(new FileInputStream("checkpoint.dat"));
            // TODO: Read int (checkpointLineNumber)
            // TODO: Read object and cast to HashMap<String,String> (index)
            checkpointLineNumber = in.readInt();
            index = (HashMap<String, String>) in.readObject();
            in.close();
            System.out.println("Loaded checkpoint from line " + checkpointLineNumber);
        } catch (FileNotFoundException e) {
            System.out.println("No checkpoint found, starting fresh");
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("Failed to load checkpoint: " + e.getMessage());
        }
    }

    private void replayLog() throws IOException {
        BufferedReader reader = new BufferedReader(new FileReader(filename));
        String line;
        int lineNumber = 0;

        while ((line = reader.readLine()) != null) {
            lineNumber++;

            if (lineNumber <= checkpointLineNumber) {
                continue;
            }

            String[] values = line.split(",");
            if (values[0].equals("DELETE")) {
                index.remove(values[1]);
            } else
                index.put(values[1], values[2]);

        }


        currentLineNumber = lineNumber;
        System.out.println("currentline after replay: " + currentLineNumber);
        reader.close();
    }

    private void compact() throws IOException {

        System.out.println("Starting compaction...");

        // Step 1: Close current writer
        writer.close();

        // Step 2: Create temp file and write all current entries
        File tempFile = new File(filename + ".tmp");
        PrintWriter tempWriter = new PrintWriter(new FileWriter(tempFile));
        currentLineNumber = 0;
        // TODO: Loop through index HashMap
        // For each entry, write: PUT,key,value
        for (Map.Entry<String, String> entry : index.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            tempWriter.println("PUT," + key + "," + value);
            currentLineNumber++;
        }
        tempWriter.flush();
        tempWriter.close();

        // Step 3: Delete old file
        File oldFile = new File(filename);
        oldFile.delete();

        // Step 4: Rename temp file to original filename
        File newfile = new File(filename);
        tempFile.renameTo(newfile);

        // Step 5: Reopen writer for new file
        writer = new PrintWriter(new FileWriter(filename, true));


        checkpointLineNumber = currentLineNumber; // What should this be?

        System.out.println("Compaction complete. Lines: " + currentLineNumber);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== Concurrency Test ===\n");

        // Clean start
        new File("data.txt").delete();
        new File("checkpoint.dat").delete();

        SimpleStorage storage = new SimpleStorage("data.txt");

        // Create 5 writer threads and 5 reader threads
        int numThreads = 5;
        int operationsPerThread = 20;

        System.out.println("Starting " + (numThreads * 2) + " threads...\n");

        // Writer threads
        for (int t = 0; t < numThreads; t++) {
            final int threadId = t;
            new Thread(() -> {
                try {
                    for (int i = 0; i < operationsPerThread; i++) {
                        storage.put("thread" + threadId + "_key" + i, "value" + i);
                        Thread.sleep(1); // Small delay to increase chance of collision
                    }
                    System.out.println("Writer thread " + threadId + " completed");
                } catch (Exception e) {
                    System.err.println("Writer thread " + threadId + " error: " + e);
                    e.printStackTrace();
                }
            }).start();
        }

        // Reader threads
        for (int t = 0; t < numThreads; t++) {
            final int threadId = t;
            new Thread(() -> {
                try {
                    for (int i = 0; i < operationsPerThread; i++) {
                        String key = "thread" + (threadId % numThreads) + "_key" + i;
                        String value = storage.get(key);
                        // Don't print every read - too noisy!
                    }
                    System.out.println("Reader thread " + threadId + " completed");
                } catch (Exception e) {
                    System.err.println("Reader thread " + threadId + " error: " + e);
                    e.printStackTrace();
                }
            }).start();
        }

        // Wait for all threads to complete
        Thread.sleep(5000); // Give threads time to finish

        System.out.println("\n=== Results ===");
        System.out.println("Total keys in database: " + storage.index.size());
        System.out.println("Expected: " + (numThreads * operationsPerThread));

        storage.close();

        // Verify data integrity
        SimpleStorage storage2 = new SimpleStorage("data.txt");
        System.out.println("After restart, keys: " + storage2.index.size());
        storage2.close();

        System.out.println("\n✅ Concurrency test complete!");
    }
}



