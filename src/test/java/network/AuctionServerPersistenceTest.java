package network;

import com.auction.manager.AuctionManager;
import com.auction.model.Auction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class AuctionServerPersistenceTest {

    @TempDir
    Path tempDir;

    private File storageFile;
    private AuctionServer server1;
    private AuctionServer server2;
    private int port1;
    private int port2;

    @BeforeEach
    void setUp() throws IOException {
        storageFile = tempDir.resolve("server_restart_test.ser").toFile();
        AuctionManager.getInstance().clear();

        try (ServerSocket s1 = new ServerSocket(0)) {
            port1 = s1.getLocalPort();
        }
        try (ServerSocket s2 = new ServerSocket(0)) {
            port2 = s2.getLocalPort();
        }
    }

    @AfterEach
    void tearDown() {
        if (server1 != null) {
            server1.stop();
        }
        if (server2 != null) {
            server2.stop();
        }
        AuctionManager.getInstance().clear();
        AuctionManager.getInstance().setAutoSave(false);
    }

    @Test
    void testServerRestartPreservesUsersAndBids() throws Exception {
        // 1. Khởi động Server lần 1 với file lưu trữ
        AuctionServer.initData(storageFile.getAbsolutePath());
        server1 = new AuctionServer(port1);
        server1.startAsync();
        waitUntilRunning(server1);

        // 2. Client kết nối, đăng ký tài khoản mới và đặt giá
        AuctionClient client1 = new AuctionClient("localhost", port1);
        CountDownLatch client1Latch = new CountDownLatch(3); // register, join, bid
        client1.addListener(new AuctionClient.AuctionEventListener() {
            @Override
            public void onBidUpdate(String auctionId, double newPrice, String bidderId, String itemId) {
                client1Latch.countDown();
            }

            @Override
            public void onMessageReceived(String rawMessage) {
                if (rawMessage.startsWith(AuctionProtocol.RES_SUCCESS)) {
                    client1Latch.countDown();
                }
            }
        });

        client1.connect();
        Thread.sleep(100);

        client1.register("RESTART-BIDDER", "RestartUser", "password123", "BIDDER");
        client1.joinAuction("AUC-001");
        client1.placeBid("AUC-001", 11_000_000);

        assertTrue(client1Latch.await(3, TimeUnit.SECONDS), "Client 1 phải nhận phản hồi thành công từ server 1");

        client1.disconnect();
        Thread.sleep(100);

        // 3. Tắt Server lần 1 (lưu toàn bộ dữ liệu ra disk)
        server1.stop();
        assertTrue(storageFile.exists(), "File lưu trữ phải tồn tại sau khi tắt server 1");

        // 4. Giả lập Server Crash / Restart: Xóa sạch RAM
        AuctionManager.getInstance().clear();
        assertNull(AuctionManager.getInstance().getUser("RESTART-BIDDER"));

        // 5. Khởi động Server lần 2 (nạp lại dữ liệu từ file storageFile)
        AuctionServer.initData(storageFile.getAbsolutePath());
        assertNotNull(AuctionManager.getInstance().getUser("RESTART-BIDDER"),
                "Tài khoản RESTART-BIDDER phải được phục hồi từ file");

        Auction restoredAuction = AuctionManager.getInstance().getAuction("AUC-001");
        assertNotNull(restoredAuction);
        assertEquals(11_000_000.0, restoredAuction.getCurrentPrice(),
                "Giá cao nhất phải được bảo toàn sau khi server restart");
        assertEquals("RESTART-BIDDER", restoredAuction.getHighestBidderId(),
                "Người thắng tạm thời phải được bảo toàn sau khi server restart");

        server2 = new AuctionServer(port2);
        server2.startAsync();
        waitUntilRunning(server2);

        // 6. Client kết nối tới Server lần 2: Đăng nhập trực tiếp không cần đăng ký
        // lại!
        AuctionClient client2 = new AuctionClient("localhost", port2);
        CountDownLatch client2Latch = new CountDownLatch(2); // login, bid
        client2.addListener(new AuctionClient.AuctionEventListener() {
            @Override
            public void onBidUpdate(String auctionId, double newPrice, String bidderId, String itemId) {
                client2Latch.countDown();
            }

            @Override
            public void onMessageReceived(String rawMessage) {
                if (rawMessage.startsWith(AuctionProtocol.RES_SUCCESS)) {
                    client2Latch.countDown();
                }
            }
        });

        client2.connect();
        Thread.sleep(100);

        client2.login("RESTART-BIDDER", "password123");
        client2.placeBid("AUC-001", 12_000_000);

        assertTrue(client2Latch.await(3, TimeUnit.SECONDS),
                "Client 2 phải đăng nhập và đặt giá thành công trên server 2");

        client2.disconnect();
    }

    @Test
    void testStartupReopensRandomEndedVehiclesForDemo() {
        AuctionManager manager = AuctionManager.getInstance();
        AuctionServer.initSampleData();

        // Đóng toàn bộ phiên VEHICLES để giả lập dữ liệu cũ đã hết giờ trước khi chạy demo
        int totalVehicles = 0;
        for (Auction a : manager.getAllAuctions()) {
            if ("VEHICLES".equalsIgnoreCase(a.getCategory())) {
                totalVehicles++;
                if (a.getStatus() == Auction.Status.RUNNING) {
                    a.finishAuction();
                }
            }
        }
        assertTrue(totalVehicles >= 3, "Phải có ít nhất 3 phiên VEHICLES mẫu");
        manager.saveState(storageFile.getAbsolutePath());

        // Giả lập khởi động lại server
        manager.clear();
        AuctionServer.initData(storageFile.getAbsolutePath());

        int openVehicles = 0;
        Auction firstOpen = null;
        for (Auction a : manager.getAllAuctions()) {
            if ("VEHICLES".equalsIgnoreCase(a.getCategory()) && a.getStatus() == Auction.Status.OPEN) {
                openVehicles++;
                if (firstOpen == null) {
                    firstOpen = a;
                }
                assertEquals(a.getStartPrice(), a.getCurrentPrice(), "Phiên đưa về OPEN phải reset về giá khởi điểm");
                assertNull(a.getHighestBidderId());
                assertTrue(a.getBidHistory().isEmpty());
                assertFalse(a.isPayoutSettled());
                assertEquals(0L, a.getEndTimeMillis());
            }
        }
        assertTrue(openVehicles >= 2 && openVehicles <= 3,
                "Khởi động lại phải đưa ngẫu nhiên 2-3 phiên VEHICLES về OPEN chờ Admin duyệt, thực tế: " + openVehicles);

        // Kiểm tra Admin có thể duyệt phiên vừa mở lại sang RUNNING bình thường
        assertNotNull(firstOpen);
        manager.approveAuctionRequest("ADMIN-01", firstOpen.getId(), 600L);
        assertEquals(Auction.Status.RUNNING, firstOpen.getStatus());
    }

    private static void waitUntilRunning(AuctionServer server) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (!server.isRunning() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25);
        }
        assertTrue(server.isRunning(), "Server phải khởi động sẵn sàng trước khi Client kết nối");
    }
}