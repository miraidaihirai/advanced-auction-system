package com.auction.observer;

import com.auction.model.Auction;
import com.auction.model.BidTransaction;

/**
 * Nhận thông báo khi phiên đấu giá có lượt đặt mới, kết thúc hoặc đã thanh toán.
 */
public interface AuctionObserver {
    void onNewBid(Auction auction, BidTransaction bid);
    default void onAuctionClosed(Auction auction) {}
    default void onAuctionPaid(Auction auction) {}
}
