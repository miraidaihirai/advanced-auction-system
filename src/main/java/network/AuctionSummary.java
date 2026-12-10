package network;

public record AuctionSummary(
    String auctionId,
    String itemId,
    double currentPrice,
    double stepPrice,
    String highestBidderId,
    String status
) {
}