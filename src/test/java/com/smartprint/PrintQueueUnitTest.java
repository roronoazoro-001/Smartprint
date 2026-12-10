package com.smartprint;

import com.smartprint.model.PrintJob;
import com.smartprint.queue.PrintQueue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the thread-safe FIFO PrintQueue data structure.
 */
class PrintQueueUnitTest {

    @Test
    void fifoOrderingAndOperationsWorkCorrectly() {
        PrintQueue queue = new PrintQueue();
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.size());
        assertNull(queue.peek());
        assertNull(queue.dequeue());

        PrintJob j1 = makeJob(101, "Report1.pdf");
        PrintJob j2 = makeJob(102, "Report2.pdf");
        PrintJob j3 = makeJob(103, "Report3.pdf");

        assertTrue(queue.enqueue(j1));
        assertTrue(queue.enqueue(j2));
        assertTrue(queue.enqueue(j3));
        assertFalse(queue.enqueue(j1), "Duplicate jobId must not be enqueued twice");

        assertFalse(queue.isEmpty());
        assertEquals(3, queue.size());
        assertEquals(101, queue.peek().getJobId());
        assertTrue(queue.displayQueue().contains("JOB-101"));

        assertEquals(101, queue.dequeue().getJobId());
        assertEquals(102, queue.dequeue().getJobId());
        assertEquals(1, queue.size());

        assertTrue(queue.removeByJobId(103));
        assertTrue(queue.isEmpty());
    }

    private PrintJob makeJob(int id, String name) {
        PrintJob j = new PrintJob();
        j.setJobId(id);
        j.setDocumentName(name);
        return j;
    }
}
