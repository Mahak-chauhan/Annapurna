// SPDX-License-Identifier: MIT
package com.example.annapurna;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ImportQueueStoreTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("import_queue", Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void enqueueDedupesAndPollsInOrder() {
        assertTrue(ImportQueueStore.enqueue(context, "https://youtu.be/a"));
        assertTrue(ImportQueueStore.enqueue(context, "https://youtu.be/b"));
        assertFalse(ImportQueueStore.enqueue(context, "https://youtu.be/a"));
        assertEquals(2, ImportQueueStore.size(context));
        assertEquals("https://youtu.be/a", ImportQueueStore.poll(context));
        assertEquals("https://youtu.be/b", ImportQueueStore.poll(context));
        assertEquals("", ImportQueueStore.poll(context));
    }

    @Test
    public void enqueueRejectsBlank() {
        assertFalse(ImportQueueStore.enqueue(context, "  "));
        assertFalse(ImportQueueStore.enqueue(context, null));
        assertEquals(0, ImportQueueStore.size(context));
    }
}
