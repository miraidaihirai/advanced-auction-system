package com.auction.storage;

import com.auction.model.Auction;
import com.auction.model.Bidder;
import com.auction.model.Seller;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new FileStorageService();
    }

    @Test
    void testSaveAndLoadSnapshot() throws Exception {
        File snapshotFile = tempDir.resolve("nested/dir/snapshot.ser").toFile();

        Seller seller = new Seller("SELLER-2", "Seller Charlie", "pass123456");
        Bidder bidder = new Bidder("BIDDER-2", "Bidder Dave", "pass123456");
        Auction auction = new Auction("AUC-200", "Artwork", "SELLER-2", 5_000_000, 200_000);

        AuctionDataSnapshot snapshot = new AuctionDataSnapshot(List.of(seller, bidder), List.of(auction));
        storageService.saveSnapshot(snapshot, snapshotFile);

        assertTrue(storageService.exists(snapshotFile));

        AuctionDataSnapshot loadedSnapshot = storageService.loadSnapshot(snapshotFile);
        assertNotNull(loadedSnapshot);
        assertEquals(2, loadedSnapshot.getUsers().size());
        assertEquals(1, loadedSnapshot.getAuctions().size());
    }

    @Test
    void testLoadNonExistentFileThrowsException() {
        File nonExistent = tempDir.resolve("does_not_exist.ser").toFile();
        assertFalse(storageService.exists(nonExistent));
        assertThrows(IOException.class, () -> storageService.loadSnapshot(nonExistent));
    }

    @Test
    void testDeleteFile() throws IOException {
        File file = tempDir.resolve("to_delete.ser").toFile();
        AuctionDataSnapshot snapshot = new AuctionDataSnapshot(
                List.of(new Bidder("B-1", "Bob", "pass123456")), List.of());
        storageService.saveSnapshot(snapshot, file);
        assertTrue(storageService.exists(file));

        assertTrue(storageService.delete(file));
        assertFalse(storageService.exists(file));
        assertFalse(storageService.delete(file));
    }
}

