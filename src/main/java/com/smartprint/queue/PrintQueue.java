package com.smartprint.queue;

import com.smartprint.model.PrintJob;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe FIFO Print Queue backed by Java's Queue<PrintJob> and LinkedList<PrintJob>.
 * Enforces strict First-In, First-Out ordering and prevents duplicate job IDs in memory.
 */
public class PrintQueue implements QueueOperations<PrintJob> {
    private final Queue<PrintJob> queue = new LinkedList<>();
    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public boolean enqueue(PrintJob job) {
        if (job == null) {
            return false;
        }
        lock.lock();
        try {
            if (containsJobIdLocked(job.getJobId())) {
                return false;
            }
            return queue.offer(job);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public PrintJob dequeue() {
        lock.lock();
        try {
            return queue.poll();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public PrintJob peek() {
        lock.lock();
        try {
            return queue.peek();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public boolean isEmpty() {
        lock.lock();
        try {
            return queue.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int size() {
        lock.lock();
        try {
            return queue.size();
        } finally {
            lock.unlock();
        }
    }

    public boolean removeByJobId(int jobId) {
        lock.lock();
        try {
            return queue.removeIf(job -> job.getJobId() == jobId);
        } finally {
            lock.unlock();
        }
    }

    public void clearAndRebuild(List<PrintJob> orderedJobs) {
        lock.lock();
        try {
            queue.clear();
            if (orderedJobs != null) {
                for (PrintJob job : orderedJobs) {
                    if (!containsJobIdLocked(job.getJobId())) {
                        queue.offer(job);
                    }
                }
            }
        } finally {
            lock.unlock();
        }
    }

    public List<PrintJob> snapshot() {
        lock.lock();
        try {
            return new ArrayList<>(queue);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public String displayQueue() {
        lock.lock();
        try {
            if (queue.isEmpty()) {
                return "FIFO Queue is empty.";
            }
            StringBuilder sb = new StringBuilder();
            int pos = 1;
            for (PrintJob job : queue) {
                sb.append(String.format("%02d. %s | %s | Copies: %d | Status: %s%n",
                        pos++, job.getJobCode(), job.getDocumentName(), job.getCopies(), job.getStatus()));
            }
            return sb.toString();
        } finally {
            lock.unlock();
        }
    }

    private boolean containsJobIdLocked(int jobId) {
        if (jobId <= 0) {
            return false;
        }
        for (PrintJob existing : queue) {
            if (existing.getJobId() == jobId) {
                return true;
            }
        }
        return false;
    }
}
