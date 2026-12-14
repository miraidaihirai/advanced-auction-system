# BidX — Hệ Thống Đấu Giá Trực Tuyến Thời Gian Thực (LTNC)

[![Java CI with Maven](https://github.com/miraidaihirai/advanced-auction-system/actions/workflows/maven.yml/badge.svg)](https://github.com/miraidaihirai/advanced-auction-system/actions/workflows/maven.yml)
![Java](https://img.shields.io/badge/Java-21-blue)
![Maven](https://img.shields.io/badge/Maven-3.6+-blue)
![JavaFX](https://img.shields.io/badge/JavaFX-21-blue)
![Tests](https://img.shields.io/badge/Tests-124%20Passing-brightgreen)
![Storage](https://img.shields.io/badge/Storage-Java%20Serialization-blue)

---

## 1. Mô tả bài toán và phạm vi hệ thống

**BidX** là hệ thống đấu giá trực tuyến thời gian thực theo mô hình **Client–Server** trên nền tảng desktop, được xây dựng bằng **Java 21**, **JavaFX 21** và **Multi-threaded TCP Socket**.

### Bài toán giải quyết
Trong các phiên đấu giá trực tuyến có nhiều người tham gia đồng thời, hệ thống cần đảm bảo:
- **Tính nhất quán dữ liệu khi tranh chấp (Concurrent Bidding)**: nhiều Bidder đặt giá cùng lúc không gây lost update hoặc race condition.
- **Cập nhật thời gian thực (Realtime Update)**: mọi biến động giá, người dẫn đầu, gia hạn giờ, trạng thái phiên và tin nhắn phòng đấu giá được đồng bộ tức thì tới tất cả Client.
- **Phân quyền chặt chẽ theo vai trò (3 Roles)** ở cả giao diện lẫn phía Server:
  - **Seller (Người bán)**: gửi yêu cầu mở phòng đấu giá (`OPEN`), theo dõi doanh thu trực tiếp, nhận thanh toán tự động và rút tiền từ ví.
  - **Admin (Quản trị viên)**: duyệt (`RUNNING`) hoặc từ chối (`CANCELED`) yêu cầu tạo phòng, giám sát/đóng phiên trực tiếp, kiểm soát người dùng và dòng tiền.
  - **Bidder (Người mua)**: duyệt sàn đấu giá, đặt giá thủ công hoặc cấu hình **Auto-Bid**, trò chuyện trong phòng, nạp/rút ví và thanh toán phiên thắng.

### Phạm vi hệ thống
- Ứng dụng Desktop Client–Server chạy trên mạng cục bộ (`localhost` hoặc LAN qua địa chỉ `Host:Port` tùy chỉnh ngay trên UI).
- Vòng đời phiên đấu giá đầy đủ 5 trạng thái: `OPEN` → `RUNNING` → `FINISHED` → `PAID` (hoặc `CANCELED`).
- Lưu trữ bền vững trạng thái hệ thống (tài khoản, phiên đấu giá, lịch sử đặt giá, giao dịch ví, lịch sử chat) bằng **Java Object Serialization** (`data/auction_data.ser`).

### Thành viên nhóm & Tài khoản mẫu

| Thành viên | Vai trò trong demo | Tài khoản mẫu | Mật khẩu |
| --- | --- | --- | --- |
| **Tuấn Đại** | Seller | `SELLER-01` | `password123` |
| **Phạm Trường** | Seller | `SELLER-02` | `password123` |
| **Xuân Thắng** | Bidder | `BIDDER-01` | `password123` |
| **Huy Hưng** | Bidder | `BIDDER-02` | `password123` |
| **BidX Admin** | Admin | `ADMIN-01` | `password123` |

---

## 2. Công nghệ sử dụng, môi trường chạy và yêu cầu cài đặt

### Công nghệ & Kiến trúc
- **Ngôn ngữ & Runtime**: Java 21 (`maven.compiler.release = 21`)
- **Build & Đóng gói**: Apache Maven 3.6+, `maven-shade-plugin` (đóng gói Fat JAR `target/OnlineAuctionApp.jar`), `javafx-maven-plugin`
- **Giao diện Desktop (UI)**: JavaFX 21 (FXML, CSS hỗ trợ chuyển đổi 2 chế độ **Dark Luxury / Light Ivory**, `LineChart` biến động giá realtime, Canvas animation 60 FPS, SVG icons, hiệu ứng âm thanh)
- **Mạng (Networking)**: Multi-threaded TCP Socket (`AuctionServer`, `ClientHandler`, `AuctionClient`), giao thức dòng UTF-8 có cấu trúc (`AuctionProtocol`), cơ chế **Heartbeat `PING`/`PONG` mỗi 20 giây** và đồng bộ thời gian đếm ngược theo đồng hồ Server
- **Design Patterns**:
  - **Singleton**: `AuctionManager`
  - **Factory Method**: `ItemFactory` (`ElectronicsFactory`, `ArtFactory`, `VehicleFactory`)
  - **Observer Pattern (qua TCP Socket)**: `AuctionSubject`, `AuctionObserver` phát sự kiện `NOTIFY` realtime
- **Xử lý đồng thời (Concurrency)**: `ReentrantLock(true)` (fair lock) trong `Auction.placeBid()`, `ConcurrentHashMap`, `CopyOnWriteArrayList`, `PriorityQueue` cho Auto-Bidding, khóa đồng bộ nguyên tử cho cộng/trừ ví
- **Lưu trữ dữ liệu**: Java Object Serialization (`FileStorageService`, `AuctionDataSnapshot` → `data/auction_data.ser`)
- **Kiểm thử & Chất lượng mã nguồn**: JUnit 5 (**124 test cases**), Checkstyle (`maven-checkstyle-plugin`), JaCoCo Coverage, GitHub Actions CI

### Yêu cầu cài đặt môi trường
- **JDK 21** trở lên
- **Apache Maven 3.6** trở lên
- **Git**
- Hệ điều hành hỗ trợ JavaFX 21 (Windows / Linux / macOS)

Kiểm tra môi trường trước khi chạy:

```bash
java -version
mvn -version
git --version
```

---

## 3. Cấu trúc thư mục và các module chính

```text
.
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   ├── com/auction/
│   │   │   │   ├── Main.java            Điểm khởi chạy CLI dự phòng
│   │   │   │   ├── exceptions/          Ngoại lệ nghiệp vụ (AuctionClosed, Authentication, InvalidBid)
│   │   │   │   ├── item/                Phân cấp sản phẩm (Item, Electronics, Art, Vehicle) & factory/
│   │   │   │   ├── manager/             AuctionManager (Singleton quản lý phiên, duyệt, thanh toán, ví, auto-bid)
│   │   │   │   ├── model/               Auction, User, Bidder, Seller, Admin, BidTransaction,
│   │   │   │   │                        AutoBidConfig, WalletTransaction, ChatMessage
│   │   │   │   ├── observer/            AuctionSubject & AuctionObserver (cơ chế thông báo realtime)
│   │   │   │   ├── session/             ClientSession (quản lý vòng đời socket, phiên đăng nhập, heartbeat)
│   │   │   │   ├── storage/             AuctionDataSnapshot, FileStorageService (lưu/khôi phục .ser)
│   │   │   │   └── ui/                  JavaFX App, Launcher, ViewManager, Controllers (LogIn, Register,
│   │   │   │                            Home, AuctionRoom, SellerDashboard, AdminDashboard, CreateRoomUI,
│   │   │   │                            ProductCard, ProductDetails) & UI helpers (ThemeManager, WalletPanel,
│   │   │   │                            EmojiPicker, PromoShowcase, Animations, SoundEffects, SvgIcons)
│   │   │   └── network/                 AuctionServer, ClientHandler, AuctionClient, AuctionProtocol,
│   │   │                                DTOs (AuctionDetail, AuctionSummary, UserProfile, WalletTxDTO, ChatMessageDTO)
│   │   └── resources/com/auction/
│   │       ├── css/                     bidx-theme.css (Dark Luxury), bidx-light.css (Light Ivory) & các stylesheet màn hình
│   │       ├── fxml/                    9 tệp giao diện FXML (LogIn, Register, Home, AuctionRoom, SellerDashboard,
│   │       │                            AdminDashboard, CreateAuctionRoom, ProductCard, ProductDetailsView)
│   │       └── images/                  Logo BidX + 22 ảnh sản phẩm mẫu
│   └── test/java/                       21 lớp kiểm thử (124 JUnit 5 test cases: unit, workflow, persistence, stress)
├── config/checkstyle/                   Cấu hình Checkstyle kiểm tra chuẩn code
├── data/                                Dữ liệu lưu trữ bền vững (`auction_data.ser`) & ảnh tải lên
├── start-server.bat                     Script khởi động nhanh Server trên Windows
├── start-client.bat                     Script khởi động nhanh Client trên Windows
├── pom.xml                              Cấu hình Maven, Checkstyle, JaCoCo và Shade Fat JAR
├── TASKS.md                             Phân công nhiệm vụ & tiến độ nhóm
└── README.md
```

### Kiến trúc hệ thống (Class Diagram & Workflow)

```mermaid
classDiagram
    class User {
        <<abstract>>
        -String id
        -String name
        -String password
        -double balance
        +getRole() String
        +addBalance(double)
        +deductBalance(double) boolean
    }
    class Bidder
    class Seller
    class Admin
    User <|-- Bidder
    User <|-- Seller
    User <|-- Admin

    class Item {
        <<abstract>>
        -int id
        -String name
        -int price
        -String imagePath
    }
    class ItemFactory {
        <<abstract>>
        +createItem() Item
    }
    Item <|-- Electronics
    Item <|-- Art
    Item <|-- Vehicle
    ItemFactory ..> Item : creates

    class AuctionObserver {
        <<interface>>
        +onNewBid(Auction, BidTransaction)
        +onAuctionClosed(Auction)
        +onAuctionPaid(Auction)
    }

    class Auction {
        -String id
        -double currentPrice
        -Status status
        -ReentrantLock lock
        +placeBid(BidTransaction) boolean
        +approveAndStart(Duration)
        +rejectRequest(String)
        +finishAuction()
        +claimPayoutSettlement() boolean
        +addChatMessage(ChatMessage)
    }
    Auction o--> BidTransaction
    Auction o--> AutoBidConfig
    Auction o--> ChatMessage
    Auction --> AuctionObserver : notifies

    class AuctionManager {
        <<Singleton>>
        +getInstance()$ AuctionManager
        +submitAuctionRequest(...) Auction
        +approveAuctionRequest(...) Auction
        +rejectAuctionRequest(...) Auction
        +placeBid(...) boolean
        +configureAutoBid(...)
        +settleAuctionFunds(Auction)
        +topUpWallet(...) double
        +withdrawWallet(...) double
        +saveState()
        +loadState()
    }
    AuctionManager o--> Auction
    AuctionManager o--> User
    AuctionManager o--> WalletTransaction

    class AuctionServer {
        -int port
        -ExecutorService clientThreadPool
        +start()
        +stop()
    }
    class ClientHandler {
        -Socket socket
        -User currentUser
        +run()
        +close()
    }
    AuctionObserver <|.. AuctionServer
    AuctionObserver <|.. ClientHandler
    AuctionServer *--> ClientHandler
    ClientHandler ..> AuctionManager
```

```mermaid
sequenceDiagram
    participant S as Seller (Tuấn Đại)
    participant A as Admin (BidX Admin)
    participant SV as AuctionServer / Manager
    participant B as Bidder (Xuân Thắng / Huy Hưng)

    S->>SV: REQUEST_AUCTION (sản phẩm, giá khởi điểm, bước giá, ảnh)
    SV-->>S: SUCCESS REQUEST_AUCTION (status = OPEN)
    SV-->>A: NOTIFY CATALOG_REFRESH

    A->>SV: APPROVE_AUCTION (auctionId)
    SV-->>A: SUCCESS APPROVE_AUCTION (status = RUNNING)
    SV-->>B: NOTIFY CATALOG_REFRESH (Hiển thị trên sàn)

    B->>SV: JOIN + CHAT_HISTORY + BID / AUTOBID
    SV-->>B: NOTIFY BID (cập nhật giá & biểu đồ realtime)
    SV-->>S: NOTIFY BID (cập nhật doanh thu trực tiếp)

    Note over SV: Hết giờ (Anti-Sniping +20s nếu bid trong 10s cuối) hoặc Admin đóng phiên
    SV->>SV: settleAuctionFunds() — Trừ ví Bidder -> Cộng ví Seller
    SV-->>B: NOTIFY WINNER
    SV-->>S: NOTIFY SELLER (+doanh thu vào ví Seller)

    S->>SV: WITHDRAW (số tiền, tài khoản ngân hàng)
    SV-->>S: SUCCESS WITHDRAW (cập nhật số dư & lịch sử ví)
```

---

## 4. Câu lệnh dòng lệnh để build, kiểm thử và chạy chương trình

Thực thi các lệnh sau từ thư mục gốc của repository:

### Build, Checkstyle & Kiểm thử
```bash
# Chạy Checkstyle và toàn bộ 124 bài kiểm thử JUnit 5
mvn clean test

# Build, chạy test và đóng gói Fat JAR tại target/OnlineAuctionApp.jar
mvn clean package

# Chạy đầy đủ build + test + Fat JAR + báo cáo độ phủ JaCoCo
mvn clean verify
```

### Chạy Server bằng dòng lệnh
```bash
# Cách 1: Chạy từ Fat JAR (khuyên dùng sau khi đã mvn clean package)
java -cp target/OnlineAuctionApp.jar network.AuctionServer

# Cách 2: Chạy trực tiếp từ target/classes (sau khi mvn compile)
java -cp target/classes network.AuctionServer
```

### Chạy Client bằng dòng lệnh
```bash
# Cách 1: Chạy nhanh từ Fat JAR (có thể mở nhiều cửa sổ Client cùng lúc)
java -jar target/OnlineAuctionApp.jar

# Cách 2: Chạy qua Maven JavaFX plugin
mvn javafx:run
```

*(Trên Windows, có thể chạy nhanh bằng cách nhấp đúp [start-server.bat](start-server.bat) và [start-client.bat](start-client.bat).)*

---

## 5. Hướng dẫn chạy Server/Client theo thứ tự cụ thể

> **Lưu ý quan trọng**: Luôn khởi động **Server trước**, sau đó mới khởi động một hoặc nhiều **Client**.

### Bước 1: Biên dịch và đóng gói mã nguồn
Mở Terminal tại thư mục gốc dự án và chạy:
```bash
mvn clean package
```
Lệnh này kiểm tra Checkstyle, chạy 124 unit/integration/stress tests và tạo file `target/OnlineAuctionApp.jar` đồng bộ hoàn toàn với mã nguồn mới nhất.

### Bước 2: Khởi động BidX Server (Terminal 1)
```bash
java -cp target/OnlineAuctionApp.jar network.AuctionServer
```
Khi thành công, console hiển thị:
```text
AUCTION SOCKET SERVER STARTED ON PORT 8888
```
Server tự động nạp dữ liệu từ `data/auction_data.ser`. Nếu file chưa tồn tại, hệ thống tự khởi tạo 5 tài khoản mẫu và **22 phiên đấu giá mẫu thuộc 5 danh mục** (`Siêu Xe`, `Đồng hồ cổ`, `Đồ điện tử`, `Nghệ thuật`, `Khác`) cùng 2 yêu cầu chờ duyệt.
*(Để reset về dữ liệu mẫu ban đầu, xóa file `data/auction_data.ser` trước khi bật Server.)*

### Bước 3: Khởi động nhiều BidX Client (Terminal 2, Terminal 3, ...)
Mở thêm 2–3 cửa sổ Terminal khác và chạy lệnh sau ở mỗi cửa sổ để mô phỏng nhiều người dùng cùng lúc:
```bash
java -jar target/OnlineAuctionApp.jar
```

### Bước 4: Kết nối và đăng nhập kiểm thử luồng nghiệp vụ
1. Tại màn hình **Đăng nhập / Đăng ký**, kiểm tra ô **Host / Port** (mặc định `localhost` và `8888`, có thể đổi sang IP LAN của máy chạy Server).
2. Đăng nhập các vai trò trên các cửa sổ Client khác nhau (mật khẩu chung `password123`):
   - **Client 1 (`SELLER-01`)**: Tạo yêu cầu mở phòng đấu giá mới → theo dõi trạng thái chờ duyệt.
   - **Client 2 (`ADMIN-01`)**: Vào Admin Dashboard → duyệt (`Approve`) yêu cầu của Seller để phòng lên sàn (`RUNNING`).
   - **Client 3 (`BIDDER-01`)** & **Client 4 (`BIDDER-02`)**: Vào phòng đấu giá → đặt giá thủ công, bật **Auto-Bid**, thử **Anti-Sniping** trong 10 giây cuối, nhắn tin realtime và kiểm tra quyết toán ví tự động sau khi kết thúc phiên.

---

## 6. Danh sách chức năng đã hoàn thành

### Phân quyền & Nghiệp vụ 3 vai trò (UI + Server)
- [x] **Đăng ký / Đăng nhập / Đăng xuất** với cấu hình `Host:Port` trực tiếp trên giao diện và quản lý phiên độc lập (`ClientSession`).
- [x] **Seller**: Tạo yêu cầu mở phòng đấu giá (`REQUEST_AUCTION`), chọn ảnh sản phẩm/nhập thông số (`itemSpecs`), theo dõi phòng đang chạy, nhận tiền tự động khi phiên kết thúc và rút tiền về ngân hàng.
- [x] **Admin**: Xem danh sách yêu cầu chờ duyệt, phê duyệt (`APPROVE_AUCTION` → `RUNNING`) hoặc từ chối kèm lý do (`REJECT_AUCTION` → `CANCELED`), giám sát/đóng phiên trực tiếp, kiểm soát danh sách người dùng và dòng tiền.
- [x] **Bidder**: Duyệt sàn theo danh mục/tìm kiếm, xem chi tiết sản phẩm, đặt giá nhanh theo bước giá, cấu hình **Auto-Bid**, xem lịch sử đấu giá và thanh toán.

### Động cơ đấu giá thời gian thực & Xử lý đồng thời
- [x] **Concurrent Bidding an toàn luồng**: Dùng fair lock `ReentrantLock(true)` trên từng `Auction`, xử lý nhiều yêu cầu đặt giá đồng thời không bị ghi đè/sai giá.
- [x] **Auto-Bidding (`PriorityQueue`)**: Tự động nâng giá hộ Bidder theo mức trần (`maxPrice`) đã cấu hình.
- [x] **Anti-Sniping (+20s trong 10s cuối)**: Khi có lượt đặt giá mới trong 10 giây cuối cùng của phiên, hệ thống tự động gia hạn thêm 20 giây và đồng bộ đồng hồ đếm ngược tới toàn bộ Client.
- [x] **Realtime Broadcast & Đồng bộ thời gian**: Đẩy cập nhật giá, biểu đồ `LineChart`, thông báo người thắng và đồng bộ `serverNowMillis` tránh lệch đồng hồ giữa các máy Client.
- [x] **Heartbeat & Xử lý mất kết nối**: Cơ chế `PING`/`PONG` mỗi 20 giây tự phát hiện và dọn dẹp kết nối chết.

### Ví điện tử, Quyết toán & Trò chuyện trực tuyến
- [x] **Tự động quyết toán (`settleAuctionFunds`)**: Tự động trừ tiền ví Bidder thắng và cộng vào ví Seller (đảm bảo idempotent, kiểm tra số dư khả dụng / reserved balance tránh mua khi không đủ tiền).
- [x] **Quản lý Ví (`BidXWalletPanel`)**: Nạp tiền (`TOPUP`), rút tiền ngân hàng (`WITHDRAW`) có kiểm tra chống thấu chi và lưu lịch sử giao dịch (`WALLET_HISTORY`).
- [x] **Chat trực tuyến bền vững & Emoji**: Chat realtime trong từng phòng đấu giá, lưu lịch sử (`CHAT_HISTORY`) qua nhiều lần đăng nhập/khởi động lại Server, tích hợp bộ chọn 48 Emoji.

### Giao diện, Lưu trữ & Kiểm thử
- [x] **Giao diện JavaFX Dual-Theme**: Chuyển đổi tức thì **Dark Luxury ↔ Light Ivory**, lưới sản phẩm responsive 4 thẻ/hàng, thông báo Toast và hiệu ứng âm thanh.
- [x] **Lưu trữ bền vững tự động**: Tự động lưu `data/auction_data.ser` sau mọi thao tác quan trọng (đăng ký, tạo/duyệt phòng, đặt giá, thanh toán, nạp/rút ví, chat).
- [x] **Kiểm thử tự động & CI**: **124 test cases JUnit 5** (unit, protocol, role workflow, persistence, concurrency stress test) + Checkstyle (0 lỗi) + GitHub Actions.

---

## 7. Video Demo

- **Link YouTube Video Demo**: [https://www.youtube.com/watch?v=qlAVYRaEhqM](https://www.youtube.com/watch?v=qlAVYRaEhqM)

Video trình bày đầy đủ quá trình chạy thực tế hệ thống:
1. Khởi động `AuctionServer` và kết nối đồng thời nhiều `AuctionClient`.
2. Luồng nghiệp vụ hoàn chỉnh giữa **Seller – Admin – Bidder**.
3. Các tình huống kỹ thuật trọng tâm: **Concurrent Bidding**, **Realtime Update**, **Auto-Bidding**, **Anti-Sniping (+20s trong 10s cuối)**, xử lý lỗi hợp lệ/số dư, quyết toán ví tự động và lưu trữ bền vững.

---

## Tài liệu liên quan

- [Phân công công việc & tiến độ nhóm (TASKS.md)](TASKS.md)
