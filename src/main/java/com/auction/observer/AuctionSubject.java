package com.auction.observer;

import com.auction.model.BidTransaction;

/**
 * Quản lý danh sách đối tượng theo dõi và gửi thông báo khi phiên có lượt đặt mới.
 */
public interface AuctionSubject {
    void addObserver(AuctionObserver observer);
    void removeObserver(AuctionObserver observer);
    void notifyObservers(BidTransaction bid);
}
