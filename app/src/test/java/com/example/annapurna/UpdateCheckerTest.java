// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UpdateCheckerTest {

    @Test
    public void isNewerVersion_detectsNewerVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("2.9.3", "2.9.2"));
        assertTrue(UpdateChecker.isNewerVersion("3.0.0", "2.9.2"));
        assertTrue(UpdateChecker.isNewerVersion("2.10.0", "2.9.2"));

        assertFalse(UpdateChecker.isNewerVersion("2.9.2", "2.9.2"));
        assertFalse(UpdateChecker.isNewerVersion("2.9.1", "2.9.2"));
        assertFalse(UpdateChecker.isNewerVersion("2.8.0", "2.9.2"));
    }
}
