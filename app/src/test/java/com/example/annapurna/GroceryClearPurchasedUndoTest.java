// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GroceryClearPurchasedUndoTest {

    private static GroceryItemEntity makeItem(int id, String name, String source,
                                              boolean purchased, long timestamp) {
        GroceryItemEntity item = new GroceryItemEntity(name, source);
        item.setId(id);
        item.setPurchased(purchased);
        item.setTimestamp(timestamp);
        return item;
    }

    @Test
    public void snapshotPurchasedItems_keepsOnlyPurchasedWithOriginalState() {
        GroceryItemEntity milk = makeItem(1, "Milk", "Manual", true, 1000L);
        GroceryItemEntity apples = makeItem(2, "Apples", "Weekly Plan", false, 2000L);
        GroceryItemEntity bread = makeItem(3, "Bread", "Manual", true, 3000L);

        List<GroceryItemEntity> snapshot = GroceryListActivity.snapshotPurchasedItems(
                Arrays.asList(milk, apples, bread));

        assertEquals(2, snapshot.size());
        assertEquals(1, snapshot.get(0).getId());
        assertEquals("Milk", snapshot.get(0).getName());
        assertEquals("Manual", snapshot.get(0).getSource());
        assertTrue(snapshot.get(0).isPurchased());
        assertEquals(1000L, snapshot.get(0).getTimestamp());
        assertEquals(3, snapshot.get(1).getId());
        assertEquals("Bread", snapshot.get(1).getName());
        assertTrue(snapshot.get(1).isPurchased());
        assertEquals(3000L, snapshot.get(1).getTimestamp());
    }

    @Test
    public void snapshotPurchasedItems_copiesAreIndependentOfOriginals() {
        GroceryItemEntity milk = makeItem(1, "Milk", "Manual", true, 1000L);

        List<GroceryItemEntity> snapshot = GroceryListActivity.snapshotPurchasedItems(
                Collections.singletonList(milk));
        milk.setName("Changed");
        milk.setPurchased(false);

        assertEquals("Milk", snapshot.get(0).getName());
        assertTrue(snapshot.get(0).isPurchased());
    }

    @Test
    public void snapshotPurchasedItems_handlesNullEmptyAndNoPurchased() {
        assertTrue(GroceryListActivity.snapshotPurchasedItems(null).isEmpty());
        assertTrue(GroceryListActivity.snapshotPurchasedItems(Collections.emptyList()).isEmpty());
        assertTrue(GroceryListActivity.snapshotPurchasedItems(Collections.singletonList(
                makeItem(1, "Milk", "Manual", false, 1000L))).isEmpty());
    }
}
