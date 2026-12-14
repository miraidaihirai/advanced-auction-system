package network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import com.auction.model.BidTransaction;

/**
 * Kết nối Socket phía Client tới AuctionServer: gửi lệnh thao tác và lắng nghe
 * thông báo realtime.
 */
public class AuctionClient {

    /**
     * Interface callback để AuctionClient đẩy dữ liệu và sự kiện realtime lên lớp
     * UI/Controller.
     */
    public interface AuctionEventListener {
        /** Được gọi khi phòng đấu giá có lượt đặt giá mới (NOTIFY BID). */
        void onBidUpdate(String auctionId, double newPrice, String bidderId, String itemId);

        /** Được gọi khi phiên đấu giá kết thúc (NOTIFY CLOSED). */
        default void onAuctionClosed(String auctionId, double finalPrice, String winnerId) {
        }

        /** Được gọi khi user hiện tại thắng phiên đấu giá (NOTIFY WINNER). */
        default void onWinnerNotification(String auctionId, double finalPrice, String itemId) {
        }

        /** Được gọi khi phiên của người bán kết thúc (NOTIFY SELLER). */
        default void onSellerNotification(String auctionId, double finalPrice, String winnerId, String itemId) {
        }

        /** Được gọi khi phiên đấu giá đã thanh toán xong (NOTIFY PAID). */
        default void onAuctionPaid(String auctionId, double finalPrice, String winnerId) {
        }

        /**
         * Được gọi khi nhận đủ danh sách lịch sử đặt giá của một phiên
         * (HISTORY_BEGIN..END).
         */
        default void onHistoryReceived(String auctionId, List<BidTransaction> history) {
        }

        /** Được gọi với mọi dòng bản tin thô từ Server (SUCCESS, ERROR, PONG...). */
        default void onMessageReceived(String rawMessage) {
        }

        /** Được gọi khi mất kết nối bất ngờ với Server. */
        default void onDisconnected() {
        }

        /** Được gọi khi nhận đủ danh sách tóm tắt các phiên đấu giá (LIST). */
        default void onAuctionListReceived(List<AuctionSummary> auctions) {
        }

        /** Được gọi khi nhận thông tin hồ sơ user hiện tại (PROFILE_DATA). */
        default void onProfileReceived(UserProfile profile) {
        }

        /** Được gọi khi nhận đủ danh sách chi tiết các phiên đấu giá (LIST_FULL). */
        default void onAuctionDetailsReceived(List<AuctionDetail> auctions) {
        }

        /** Được gọi khi nhận đủ lịch sử giao dịch ví (WALLET_HISTORY). */
        default void onWalletHistoryReceived(List<WalletTxDTO> transactions) {
        }

        /** Được gọi khi nhận đủ danh sách người dùng cho Admin (LIST_USERS). */
        default void onUsersListReceived(List<UserProfile> users) {
        }

        /** Được gọi khi Server báo danh mục phiên đấu giá có thay đổi cần tải lại. */
        default void onCatalogRefresh() {
        }

        /** Được gọi khi có tin nhắn chat mới trong phòng đấu giá (NOTIFY CHAT). */
        default void onChatMessageReceived(
                String auctionId,
                String senderId,
                String senderName,
                String role,
                String message) {
        }

        /** Được gọi khi nhận đủ lịch sử chat của một phòng đấu giá (CHAT_HISTORY). */
        default void onChatHistoryReceived(String auctionId, List<ChatMessageDTO> messages) {
        }
    }

    private final String host;
    private final int port;
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private Thread listenerThread;
    private volatile boolean connected = false;

    private final List<AuctionEventListener> listeners = new CopyOnWriteArrayList<>();

    /** Khởi tạo Client với địa chỉ host và cổng port của AuctionServer. */
    public AuctionClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /** Đăng ký một listener (UI/Controller) để nhận sự kiện từ Server. */
    public void addListener(AuctionEventListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /** Hủy đăng ký listener (gọi khi đóng màn hình để tránh rò rỉ bộ nhớ). */
    public void removeListener(AuctionEventListener listener) {
        listeners.remove(listener);
    }

    /**
     * Sao chép toàn bộ listener sang một AuctionClient khác (hữu ích khi
     * reconnect).
     */
    public void copyListenersTo(AuctionClient target) {
        if (target == null || target == this) {
            return;
        }
        for (AuctionEventListener listener : listeners) {
            target.addListener(listener);
        }
    }

    /**
     * Mở kết nối TCP tới Server và khởi chạy luồng nền listenLoop để đọc phản hồi.
     */
    public synchronized void connect() throws IOException {
        if (connected) {
            return;
        }

        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        connected = true;

        listenerThread = new Thread(this::listenLoop, "auction-client-listener");
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    /**
     * Vòng lặp chạy trên luồng nền: liên tục đọc từng dòng từ Server, gom các khối
     * BEGIN..END,
     * giải mã bản tin và phát sự kiện tới danh sách listeners.
     */
    private void listenLoop() {
        List<BidTransaction> currentHistoryBuffer = null;
        String currentHistoryAuctionId = null;

        List<AuctionSummary> currentAuctionBuffer = null;
        List<AuctionDetail> currentFullAuctionBuffer = null;
        List<WalletTxDTO> currentWalletBuffer = null;
        List<UserProfile> currentUsersBuffer = null;
        List<ChatMessageDTO> currentChatHistoryBuffer = null;
        String currentChatHistoryAuctionId = null;
        // Server gửi danh sách đấu giá theo từng dòng riêng biệt
        try {
            String line;
            while (connected && (line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }

                // Notify raw message
                for (AuctionEventListener l : listeners) {
                    try {
                        l.onMessageReceived(line);
                    } catch (Exception ignored) {
                    }
                }
                if (line.equals(AuctionProtocol.AUCTIONS_BEGIN)) {

                    currentAuctionBuffer = new ArrayList<>();

                } else if (line.startsWith("AUCTION ")
                        && currentAuctionBuffer != null) {

                    try {
                        currentAuctionBuffer.add(parseAuctionLine(line));
                    } catch (IllegalArgumentException e) {
                        System.err.println(
                                "[AuctionClient] Dữ liệu phiên đấu giá không hợp lệ: " + line);
                    }

                } else if (line.equals(AuctionProtocol.AUCTIONS_END)
                        && currentAuctionBuffer != null) {

                    List<AuctionSummary> auctionList = List.copyOf(currentAuctionBuffer);

                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onAuctionListReceived(auctionList);
                        } catch (Exception ignored) {
                        }
                    }

                    currentAuctionBuffer = null;
                } else if (line.equals(AuctionProtocol.AUCTIONS_FULL_BEGIN)) {
                    currentFullAuctionBuffer = new ArrayList<>();
                } else if (line.startsWith(AuctionProtocol.AUCTION_FULL_PREFIX) && currentFullAuctionBuffer != null) {
                    try {
                        currentFullAuctionBuffer.add(parseAuctionDetailLine(line));
                    } catch (IllegalArgumentException e) {
                        System.err.println("[AuctionClient] Dữ liệu AUCTION_FULL không hợp lệ: " + line);
                    }
                } else if (line.equals(AuctionProtocol.AUCTIONS_FULL_END) && currentFullAuctionBuffer != null) {
                    List<AuctionDetail> detailList = List.copyOf(currentFullAuctionBuffer);
                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onAuctionDetailsReceived(detailList);
                        } catch (Exception ignored) {
                        }
                    }
                    currentFullAuctionBuffer = null;
                } else if (line.startsWith(AuctionProtocol.PROFILE_DATA_PREFIX)) {
                    try {
                        UserProfile profile = parseProfileLine(line);
                        for (AuctionEventListener listener : listeners) {
                            try {
                                listener.onProfileReceived(profile);
                            } catch (Exception ignored) {
                            }
                        }
                    } catch (IllegalArgumentException e) {
                        System.err.println("[AuctionClient] Dữ liệu PROFILE_DATA không hợp lệ: " + line);
                    }
                } else if (line.equals(AuctionProtocol.WALLET_BEGIN)) {
                    currentWalletBuffer = new ArrayList<>();
                } else if (line.startsWith(AuctionProtocol.WALLET_TX_PREFIX) && currentWalletBuffer != null) {
                    try {
                        currentWalletBuffer.add(parseWalletTxLine(line));
                    } catch (IllegalArgumentException e) {
                        System.err.println("[AuctionClient] Dữ liệu WALLET_TX không hợp lệ: " + line);
                    }
                } else if (line.equals(AuctionProtocol.WALLET_END) && currentWalletBuffer != null) {
                    List<WalletTxDTO> walletList = List.copyOf(currentWalletBuffer);
                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onWalletHistoryReceived(walletList);
                        } catch (Exception ignored) {
                        }
                    }
                    currentWalletBuffer = null;
                } else if (line.equals(AuctionProtocol.USERS_BEGIN)) {
                    currentUsersBuffer = new ArrayList<>();
                } else if (line.startsWith(AuctionProtocol.USER_ROW_PREFIX) && currentUsersBuffer != null) {
                    try {
                        currentUsersBuffer.add(parseUserRowLine(line));
                    } catch (IllegalArgumentException e) {
                        System.err.println("[AuctionClient] Dữ liệu USER_ROW không hợp lệ: " + line);
                    }
                } else if (line.equals(AuctionProtocol.USERS_END) && currentUsersBuffer != null) {
                    List<UserProfile> usersList = List.copyOf(currentUsersBuffer);
                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onUsersListReceived(usersList);
                        } catch (Exception ignored) {
                        }
                    }
                    currentUsersBuffer = null;
                } else if (line.equals(AuctionProtocol.NOTIFY_CATALOG_REFRESH)) {
                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onCatalogRefresh();
                        } catch (Exception ignored) {
                        }
                    }
                } else if (line.startsWith(AuctionProtocol.CHAT_HISTORY_BEGIN)) {
                    String[] parts = line.split("\\s+", 2);
                    currentChatHistoryAuctionId = parts.length >= 2 ? parts[1].trim() : "";
                    currentChatHistoryBuffer = new ArrayList<>();
                } else if (line.startsWith(AuctionProtocol.CHAT_ROW_PREFIX) && currentChatHistoryBuffer != null) {
                    String payload = line.substring(AuctionProtocol.CHAT_ROW_PREFIX.length());
                    String[] parts = payload.split("\\|", 6);
                    if (parts.length >= 6) {
                        currentChatHistoryBuffer.add(new ChatMessageDTO(
                                parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]));
                    }
                } else if (line.equals(AuctionProtocol.CHAT_HISTORY_END) && currentChatHistoryBuffer != null) {
                    List<ChatMessageDTO> chatList = List.copyOf(currentChatHistoryBuffer);
                    String histAucId = currentChatHistoryAuctionId != null ? currentChatHistoryAuctionId : "";
                    for (AuctionEventListener listener : listeners) {
                        try {
                            listener.onChatHistoryReceived(histAucId, chatList);
                        } catch (Exception ignored) {
                        }
                    }
                    currentChatHistoryBuffer = null;
                    currentChatHistoryAuctionId = null;
                } else if (line.startsWith(AuctionProtocol.NOTIFY_CHAT_PREFIX)) {
                    String payload = line.substring(AuctionProtocol.NOTIFY_CHAT_PREFIX.length());
                    String[] parts = payload.split("\\|", 5);
                    if (parts.length >= 5) {
                        for (AuctionEventListener listener : listeners) {
                            try {
                                listener.onChatMessageReceived(parts[0], parts[1], parts[2], parts[3], parts[4]);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
                // Xử lý các thông báo realtime từ Server
                try {
                    if (line.startsWith(AuctionProtocol.NOTIFY_BID_PREFIX)) {
                        // Định dạng: NOTIFY BID <auctionId> <newPrice> <bidderId> <itemId>
                        // Giới hạn tách 6 phần để giữ nguyên tên sản phẩm có dấu cách
                        String[] parts = line.split("\\s+", 6);
                        if (parts.length >= 6) {
                            String auctionId = parts[2];
                            double newPrice = Double.parseDouble(parts[3].replace(',', '.'));
                            String bidderId = parts[4];
                            String itemId = parts[5];
                            for (AuctionEventListener l : listeners) {
                                try {
                                    l.onBidUpdate(auctionId, newPrice, bidderId, itemId);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.NOTIFY_CLOSED_PREFIX)) {
                        // NOTIFY CLOSED <auctionId> <finalPrice> <winnerId>
                        String[] parts = line.split("\\s+");
                        if (parts.length >= 5) {
                            String auctionId = parts[2];
                            double finalPrice = Double.parseDouble(parts[3].replace(',', '.'));
                            String winnerId = parts[4];
                            for (AuctionEventListener l : listeners) {
                                try {
                                    l.onAuctionClosed(auctionId, finalPrice, winnerId);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.NOTIFY_WINNER_PREFIX)) {
                        // NOTIFY WINNER <auctionId> <finalPrice> <itemId>
                        String[] parts = line.split("\\s+", 5);
                        if (parts.length >= 5) {
                            String auctionId = parts[2];
                            double finalPrice = Double.parseDouble(parts[3].replace(',', '.'));
                            String itemId = parts[4];
                            for (AuctionEventListener l : listeners) {
                                try {
                                    l.onWinnerNotification(auctionId, finalPrice, itemId);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.NOTIFY_SELLER_PREFIX)) {
                        // NOTIFY SELLER <auctionId> <finalPrice> <winnerId> <itemId>
                        String[] parts = line.split("\\s+", 6);
                        if (parts.length >= 6) {
                            String auctionId = parts[2];
                            double finalPrice = Double.parseDouble(parts[3].replace(',', '.'));
                            String winnerId = parts[4];
                            String itemId = parts[5];
                            for (AuctionEventListener l : listeners) {
                                try {
                                    l.onSellerNotification(auctionId, finalPrice, winnerId, itemId);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.NOTIFY_PAID_PREFIX)) {
                        // NOTIFY PAID <auctionId> <finalPrice> <winnerId>
                        String[] parts = line.split("\\s+");
                        if (parts.length >= 5) {
                            String auctionId = parts[2];
                            double finalPrice = Double.parseDouble(parts[3].replace(',', '.'));
                            String winnerId = parts[4];
                            for (AuctionEventListener l : listeners) {
                                try {
                                    l.onAuctionPaid(auctionId, finalPrice, winnerId);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.HISTORY_BEGIN)) {
                        // HISTORY_BEGIN <auctionId> <count>
                        String[] parts = line.split("\\s+");
                        if (parts.length >= 2) {
                            currentHistoryAuctionId = parts[1];
                            currentHistoryBuffer = new ArrayList<>();
                        }
                    } else if (line.startsWith("TX ") && currentHistoryBuffer != null) {
                        // TX <id> <auctionId> <bidderId> <amount> <timestamp>
                        String[] parts = line.split("\\s+");
                        if (parts.length >= 5) {
                            try {
                                String txId = parts[1];
                                String aucId = parts[2];
                                String bidderId = parts[3];
                                double amt = Double.parseDouble(parts[4].replace(',', '.'));
                                BidTransaction tx = new BidTransaction(txId, aucId, bidderId, amt);
                                if (parts.length >= 6) {
                                    tx.setTimestamp(java.time.LocalDateTime.parse(parts[5]));
                                }
                                currentHistoryBuffer.add(tx);
                            } catch (Exception ignored) {
                            }
                        }
                    } else if (line.startsWith(AuctionProtocol.HISTORY_END)) {
                        // HISTORY_END <auctionId>
                        String[] parts = line.split("\\s+");
                        String aucId = parts.length >= 2 ? parts[1] : currentHistoryAuctionId;
                        List<BidTransaction> history = (currentHistoryBuffer != null)
                                ? List.copyOf(currentHistoryBuffer)
                                : Collections.emptyList();
                        for (AuctionEventListener l : listeners) {
                            try {
                                l.onHistoryReceived(aucId, history);
                            } catch (Exception ignored) {
                            }
                        }
                        currentHistoryBuffer = null;
                        currentHistoryAuctionId = null;
                    }
                } catch (NumberFormatException e) {
                    System.err.println("[AuctionClient] Dữ liệu số không hợp lệ từ Server: " + line);
                }
            }
        } catch (IOException e) {
            if (connected) {
                System.out.printf("[AuctionClient] Connection lost: %s%n", e.getMessage());
            }
        } finally {
            boolean wasConnected = connected;
            disconnect();
            if (wasConnected) {
                for (AuctionEventListener listener : listeners) {
                    try {
                        listener.onDisconnected();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    /** Giải mã một dòng "AUCTION ..." thành đối tượng tóm tắt AuctionSummary. */
    private AuctionSummary parseAuctionLine(String line) {

        String[] parts = line.trim().split("\\s+");

        if (parts.length < 7 || !parts[0].equals("AUCTION")) {
            throw new IllegalArgumentException("Sai định dạng AUCTION");
        }
        // Định dạng: AUCTION <id> <tên sản phẩm...> <giá hiện tại> <bước giá> <người
        // dẫn đầu> <trạng thái>
        // Đếm ngược 4 trường cuối để lấy trọn tên sản phẩm có chứa dấu cách
        int currentPriceIndex = parts.length - 4;

        String auctionId = parts[1];

        String itemId = String.join(
                " ",
                java.util.Arrays.copyOfRange(
                        parts,
                        2,
                        currentPriceIndex));

        try {
            double currentPrice = Double.parseDouble(
                    parts[currentPriceIndex].replace(',', '.'));

            double stepPrice = Double.parseDouble(
                    parts[currentPriceIndex + 1].replace(',', '.'));

            String highestBidderId = parts[currentPriceIndex + 2];
            String status = parts[currentPriceIndex + 3];

            return new AuctionSummary(
                    auctionId,
                    itemId,
                    currentPrice,
                    stepPrice,
                    highestBidderId,
                    status);

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    "Giá đấu không đúng định dạng", e);
        }
    }

    /**
     * Gửi một dòng lệnh thô lên Server (tự loại bỏ ký tự xuống dòng để không vỡ
     * giao thức).
     */
    public synchronized void sendRaw(String command) {
        if (!connected || out == null) {
            throw new IllegalStateException("Client is not connected to server");
        }
        String sanitizedCommand = command != null ? command.replace("\r", " ").replace("\n", " ") : "";
        out.println(sanitizedCommand);
    }

    /** Gửi lệnh LOGIN để đăng nhập tài khoản. */
    public void login(String userId, String password) {
        sendRaw(String.format("%s %s %s", AuctionProtocol.CMD_LOGIN, userId, password));
    }

    /** Gửi lệnh REGISTER để đăng ký tài khoản mới với vai trò chỉ định. */
    public void register(String userId, String name, String password, String role) {
        sendRaw(String.format("%s %s %s %s %s", AuctionProtocol.CMD_REGISTER, userId, name, password, role));
    }

    /**
     * Gửi lệnh JOIN để vào phòng đấu giá và nhận thông báo realtime của phiên đó.
     */
    public void joinAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_JOIN, auctionId));
    }

    /** Gửi lệnh LEAVE để rời phòng đấu giá và ngừng nhận thông báo của phiên đó. */
    public void leaveAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_LEAVE, auctionId));
    }

    /** Gửi lệnh BID để đặt giá mới cho phiên đấu giá. */
    public void placeBid(String auctionId, double amount) {
        sendRaw(String.format(Locale.US, "%s %s %.2f", AuctionProtocol.CMD_BID, auctionId, amount));
    }

    /** Gửi lệnh LIST để yêu cầu danh sách tóm tắt các phiên đấu giá. */
    public void requestList() {
        sendRaw(AuctionProtocol.CMD_LIST);
    }

    /** Gửi lệnh INFO để xem thông tin hiện tại của một phiên đấu giá. */
    public void requestInfo(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_INFO, auctionId));
    }

    /** Gửi lệnh HISTORY để lấy lịch sử đặt giá của một phiên đấu giá. */
    public void requestHistory(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_HISTORY, auctionId));
    }

    /** Gửi lệnh PING (heartbeat) để giữ kết nối không bị timeout phía Server. */
    public void ping() {
        sendRaw(AuctionProtocol.CMD_PING);
    }

    /** Gửi lệnh START để bắt đầu phiên đấu giá với thời lượng mặc định. */
    public void startAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_START, auctionId));
    }

    /** Gửi lệnh START để bắt đầu phiên đấu giá với thời lượng tùy chọn (giây). */
    public void startAuction(String auctionId, int durationSeconds) {
        sendRaw(String.format("%s %s %d", AuctionProtocol.CMD_START, auctionId, durationSeconds));
    }

    /** Gửi lệnh CLOSE để đóng sớm một phiên đấu giá. */
    public void closeAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_CLOSE, auctionId));
    }

    /** Gửi lệnh PAY để thanh toán cho phiên đấu giá đã thắng. */
    public void payAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_PAY, auctionId));
    }

    /** Gửi lệnh PROFILE để lấy thông tin hồ sơ và số dư của user hiện tại. */
    public void requestProfile() {
        sendRaw(AuctionProtocol.CMD_PROFILE);
    }

    /** Gửi lệnh LIST_FULL để lấy danh sách đầy đủ chi tiết mọi phiên đấu giá. */
    public void requestFullList() {
        sendRaw(AuctionProtocol.CMD_LIST_FULL);
    }

    /**
     * Gửi yêu cầu tạo phiên đấu giá mới (không kèm thông số kỹ thuật itemSpecs).
     */
    public void requestAuction(
            String itemName,
            String category,
            double startPrice,
            double stepPrice,
            long durationSeconds,
            String imageKey,
            String description) {
        requestAuction(itemName, category, startPrice, stepPrice, durationSeconds, imageKey, description, "");
    }

    /**
     * Gửi lệnh REQUEST_AUCTION để người bán đề xuất tạo phiên đấu giá mới (đầy đủ
     * thông số).
     */
    public void requestAuction(
            String itemName,
            String category,
            double startPrice,
            double stepPrice,
            long durationSeconds,
            String imageKey,
            String description,
            String itemSpecs) {
        String payload = String.format(Locale.US, "%s|%s|%.2f|%.2f|%d|%s|%s|%s",
                AuctionProtocol.sanitizeField(itemName),
                AuctionProtocol.sanitizeField(category),
                startPrice,
                stepPrice,
                durationSeconds,
                AuctionProtocol.sanitizeField(imageKey),
                AuctionProtocol.sanitizeField(description),
                AuctionProtocol.sanitizeField(itemSpecs));
        sendRaw(AuctionProtocol.CMD_REQUEST_AUCTION + " " + payload);
    }

    /** Gửi lệnh UPDATE_AUCTION để chỉnh sửa thông tin phiên đấu giá chưa mở. */
    public void updateAuction(
            String auctionId,
            String itemName,
            String category,
            double startPrice,
            double stepPrice,
            long durationSeconds,
            String imageKey,
            String description,
            String itemSpecs) {
        String payload = String.format(Locale.US, "%s|%s|%s|%.2f|%.2f|%d|%s|%s|%s",
                AuctionProtocol.sanitizeField(auctionId),
                AuctionProtocol.sanitizeField(itemName),
                AuctionProtocol.sanitizeField(category),
                startPrice,
                stepPrice,
                durationSeconds,
                AuctionProtocol.sanitizeField(imageKey),
                AuctionProtocol.sanitizeField(description),
                AuctionProtocol.sanitizeField(itemSpecs));
        sendRaw(AuctionProtocol.CMD_UPDATE_AUCTION + " " + payload);
    }

    /** Gửi lệnh DELETE_AUCTION để xóa một phiên đấu giá. */
    public void deleteAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_DELETE_AUCTION, AuctionProtocol.sanitizeField(auctionId)));
    }

    /** Gửi lệnh APPROVE_AUCTION để Admin duyệt phiên với thời lượng đề xuất sẵn. */
    public void approveAuction(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_APPROVE_AUCTION, auctionId));
    }

    /**
     * Gửi lệnh APPROVE_AUCTION để Admin duyệt phiên và ghi đè thời lượng chạy
     * (giây).
     */
    public void approveAuction(String auctionId, long durationSeconds) {
        sendRaw(String.format("%s %s %d", AuctionProtocol.CMD_APPROVE_AUCTION, auctionId, durationSeconds));
    }

    /** Gửi lệnh REJECT_AUCTION để Admin từ chối phiên đấu giá kèm lý do. */
    public void rejectAuction(String auctionId, String reason) {
        sendRaw(String.format("%s %s|%s",
                AuctionProtocol.CMD_REJECT_AUCTION,
                AuctionProtocol.sanitizeField(auctionId),
                AuctionProtocol.sanitizeField(reason)));
    }

    /**
     * Gửi lệnh AUTOBID để bật tự động đặt giá tới mức trần maxBid với bước tăng
     * increment.
     */
    public void configureAutoBid(String auctionId, double maxBid, double increment) {
        sendRaw(String.format(Locale.US, "%s %s %.2f %.2f",
                AuctionProtocol.CMD_AUTOBID, auctionId, maxBid, increment));
    }

    /** Gửi lệnh AUTOBID_OFF để tắt tự động đặt giá cho phiên. */
    public void cancelAutoBid(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_AUTOBID_OFF, auctionId));
    }

    /** Gửi lệnh WALLET_HISTORY để lấy lịch sử giao dịch ví của user hiện tại. */
    public void requestWalletHistory() {
        sendRaw(AuctionProtocol.CMD_WALLET_HISTORY);
    }

    /** Gửi lệnh TOPUP để nạp tiền vào ví (không ghi rõ kênh nạp). */
    public void topUpWallet(double amount) {
        sendRaw(String.format(Locale.US, "%s %.2f", AuctionProtocol.CMD_TOPUP, amount));
    }

    /** Gửi lệnh TOPUP để nạp tiền vào ví kèm tên kênh/phương thức nạp. */
    public void topUpWallet(double amount, String channel) {
        String safeChannel = AuctionProtocol.sanitizeField(channel);
        if (safeChannel.isEmpty()) {
            topUpWallet(amount);
            return;
        }
        sendRaw(String.format(Locale.US, "%s %.2f %s", AuctionProtocol.CMD_TOPUP, amount, safeChannel));
    }

    /** Gửi lệnh WITHDRAW để rút tiền từ ví về tài khoản đích destination. */
    public void withdrawWallet(double amount, String destination) {
        String safeDest = AuctionProtocol.sanitizeField(destination);
        if (safeDest.isEmpty()) {
            sendRaw(String.format(Locale.US, "%s %.2f", AuctionProtocol.CMD_WITHDRAW, amount));
            return;
        }
        sendRaw(String.format(Locale.US, "%s %.2f %s", AuctionProtocol.CMD_WITHDRAW, amount, safeDest));
    }

    /** Gửi lệnh LIST_USERS để Admin lấy danh sách toàn bộ người dùng. */
    public void requestUsersList() {
        sendRaw(AuctionProtocol.CMD_LIST_USERS);
    }

    /** Gửi lệnh CHAT để nhắn tin realtime trong phòng đấu giá. */
    public void sendRoomChat(String auctionId, String message) {
        sendRaw(String.format("%s %s|%s",
                AuctionProtocol.CMD_CHAT,
                AuctionProtocol.sanitizeField(auctionId),
                AuctionProtocol.sanitizeField(message)));
    }

    /** Gửi lệnh CHAT_HISTORY để tải lại lịch sử chat của một phòng đấu giá. */
    public void requestChatHistory(String auctionId) {
        sendRaw(String.format("%s %s", AuctionProtocol.CMD_CHAT_HISTORY, AuctionProtocol.sanitizeField(auctionId)));
    }

    /** Giải mã dòng "PROFILE_DATA id|role|balance|name" thành UserProfile. */
    private UserProfile parseProfileLine(String line) {
        String payload = line.substring(AuctionProtocol.PROFILE_DATA_PREFIX.length());
        String[] parts = payload.split("\\|", 4);
        if (parts.length < 4) {
            throw new IllegalArgumentException("Invalid PROFILE_DATA");
        }
        return new UserProfile(
                parts[0],
                parts[3],
                parts[1],
                Double.parseDouble(parts[2].replace(',', '.')));
    }

    /** Giải mã dòng "USER_ROW id|name|role|balance" thành UserProfile. */
    private UserProfile parseUserRowLine(String line) {
        String payload = line.substring(AuctionProtocol.USER_ROW_PREFIX.length());
        String[] parts = payload.split("\\|", 4);
        if (parts.length < 4) {
            throw new IllegalArgumentException("Invalid USER_ROW");
        }
        return new UserProfile(
                parts[0],
                parts[1],
                parts[2],
                Double.parseDouble(parts[3].replace(',', '.')));
    }

    /** Giải mã dòng "AUCTION_FULL ..." (ngăn cách bởi '|') thành AuctionDetail. */
    private AuctionDetail parseAuctionDetailLine(String line) {
        String payload = line.substring(AuctionProtocol.AUCTION_FULL_PREFIX.length());
        String[] parts = payload.split("\\|", -1);
        if (parts.length < 17) {
            throw new IllegalArgumentException("Invalid AUCTION_FULL");
        }
        String specs = parts.length > 17 ? parts[17] : "";
        long serverEndTimeMillis = Long.parseLong(parts[10]);
        long serverNowMillis = (parts.length > 18 && !parts[18].isBlank()) ? Long.parseLong(parts[18]) : 0L;
        long effectiveEndTimeMillis = (serverNowMillis > 0 && serverEndTimeMillis > 0)
                ? (System.currentTimeMillis() + Math.max(0L, serverEndTimeMillis - serverNowMillis))
                : serverEndTimeMillis;
        return new AuctionDetail(
                parts[0],
                parts[1],
                parts[2],
                parts[3],
                parts[4],
                Double.parseDouble(parts[5].replace(',', '.')),
                Double.parseDouble(parts[6].replace(',', '.')),
                Double.parseDouble(parts[7].replace(',', '.')),
                parts[8],
                parts[9],
                serverEndTimeMillis,
                Long.parseLong(parts[11]),
                Integer.parseInt(parts[12]),
                "1".equals(parts[13]),
                parts[14],
                parts[15],
                parts[16],
                specs,
                effectiveEndTimeMillis);
    }

    /** Giải mã dòng "WALLET_TX ..." (9 cột ngăn cách bởi '|') thành WalletTxDTO. */
    private WalletTxDTO parseWalletTxLine(String line) {
        String payload = line.substring(AuctionProtocol.WALLET_TX_PREFIX.length());
        String[] parts = payload.split("\\|", 9);
        if (parts.length < 9) {
            throw new IllegalArgumentException("Invalid WALLET_TX");
        }
        return new WalletTxDTO(
                parts[0],
                parts[1],
                parts[2],
                parts[3],
                parts[4],
                parts[5],
                Double.parseDouble(parts[6].replace(',', '.')),
                Double.parseDouble(parts[7].replace(',', '.')),
                parts[8]);
    }

    /** Gửi lệnh QUIT và đóng kết nối Socket tới Server. */
    public synchronized void disconnect() {
        if (!connected) {
            return;
        }
        connected = false;

        try {
            if (out != null) {
                out.println(AuctionProtocol.CMD_QUIT);
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }

    /** Kiểm tra Client hiện có đang kết nối sống tới Server hay không. */
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }
}
