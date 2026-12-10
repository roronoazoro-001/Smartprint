package com.smartprint.queue;

/**
 * Abstraction defining standard FIFO Queue operations.
 */
public interface QueueOperations<T> {
    boolean enqueue(T item);

    T dequeue();

    T peek();

    boolean isEmpty();

    int size();

    String displayQueue();
}
