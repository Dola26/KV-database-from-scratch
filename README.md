# KV Database From Scratch

A simple yet robust key-value database implementation built from scratch in Java, featuring write-ahead logging, checkpointing, log compaction, and concurrent access support.

## Features

- **Write-Ahead Logging (WAL)**: All operations are logged to disk before being applied to the in-memory index
- **Checkpointing**: Periodic snapshots of the database state for faster recovery
- **Log Compaction**: Automatic cleanup of redundant log entries to maintain performance
- **Concurrency Support**: Thread-safe operations using read-write locks
- **Crash Recovery**: Automatic recovery from checkpoints and log replay

## Architecture

### Core Components

1. **In-Memory Index**: HashMap for fast key-value lookups
2. **Write-Ahead Log**: Append-only log file (`data.txt`) for durability
3. **Checkpoint Files**: Serialized snapshots (`checkpoint.dat`) for quick recovery
4. **Read-Write Locks**: ReentrantReadWriteLock for concurrent access

### Operations

- `put(key, value)`: Insert or update a key-value pair
- `get(key)`: Retrieve value for a given key
- `delete(key)`: Remove a key-value pair

### Performance Optimizations

- **Automatic Checkpointing**: Triggered every 5 operations to limit log replay time
- **Log Compaction**: Runs every 30 operations to remove redundant entries
- **Concurrent Reads**: Multiple threads can read simultaneously
- **Exclusive Writes**: Write operations are serialized to maintain consistency

## Getting Started

### Prerequisites

- Java 21 or higher
- Maven

### Build

```bash
./mvnw clean install
```

### Run

```bash
./mvnw spring-boot:run
```

Or run the standalone test:

```bash
mvn compile exec:java -Dexec.mainClass="com.dola.database.SimpleStorage"
```

## Usage Example

```java
SimpleStorage storage = new SimpleStorage("data.txt");

// Insert data
storage.put("name", "John");
storage.put("age", "30");

// Retrieve data
String name = storage.get("name"); // Returns "John"

// Delete data
storage.delete("age");

// Close and checkpoint
storage.close();
```

## Concurrency Test

The included concurrency test spawns 10 threads (5 writers, 5 readers) to validate thread safety:

- Writers perform 20 PUT operations each
- Readers perform 20 GET operations each
- All operations are thread-safe with proper locking

## How It Works

### Write Path
1. Acquire write lock
2. Append operation to WAL
3. Flush to disk
4. Update in-memory index
5. Check if checkpoint/compaction needed
6. Release write lock

### Read Path
1. Acquire read lock
2. Lookup key in in-memory index
3. Release read lock

### Recovery Path
1. Load last checkpoint (if exists)
2. Replay log entries after checkpoint
3. Rebuild in-memory index

### Compaction
When the operation count reaches the threshold:
1. Write all current key-value pairs to temp file
2. Replace old log with compacted version
3. Reset counters

## Technical Details

- **Checkpoint Threshold**: 5 operations
- **Compaction Threshold**: 30 operations
- **Concurrency**: Read-write locks (multiple readers OR single writer)
- **Persistence**: File-based storage with serialization

## License

This is an educational project built to understand database internals.
