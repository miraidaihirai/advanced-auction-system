package com.auction.manager;

import com.auction.model.Auction;
import com.auction.model.BidTransaction;
import com.auction.model.Bidder;
import com.auction.model.Seller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TransactionHistoryManagerTest {

    @TempDir
    Path tempDir;

    private AuctionManager manager;
    private File storageFile;

    @BeforeEach
    void setUp() {
        manager = AuctionManager.getInstance();
        manager.clear();
        storageFile = tempDir.resolve("history_test_data.ser").toFile();
        manager.setStoragePath(storageFile.getAbsolutePath());
        manager.setAutoSave(false);
    }

    @AfterEach
    void tearDown() {
        manager.clear();
        manager.setAutoSave(false);
    }

    @Test
    void testTransactionHistoryPreservedInSnapshotAcrossRestart() {
        Seller seller = new Seller("S-SNAP", "Seller", "password123");
        Bidder bidder = new Bidder("B-SNAP", "Bidder", "password123");
        manager.registerUser(seller);
        manager.registerUser(bidder);

        Auction auc = new Auction("AUC-SNAP", "Camera", seller.getId(), 5_000_000, 200_000);
        auc.startAuction();
        manager.addAuction(auc);

        manager.placeBid("AUC-SNAP", bidder.getId(), "password123", 5_500_000);

        manager.saveState(storageFile);
        assertTrue(storageFile.exists());

        manager.clear();
        assertEquals(0, manager.getAllTransactions().size());

        boolean restored = manager.loadState(storageFile);
        assertTrue(restored);

        List<BidTransaction> restoredTxs = manager.getAllTransactions();
        assertEquals(1, restoredTxs.size());
        assertEquals("AUC-SNAP", restoredTxs.get(0).getAuctionId());
        assertEquals("B-SNAP", restoredTxs.get(0).getBidderId());
        assertEquals(5_500_000.0, restoredTxs.get(0).getAmount());
    }
}

