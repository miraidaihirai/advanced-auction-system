package com.auction.model;

import com.auction.observer.AuctionObserver;

/**
 * Tài khoản quản trị viên, có thể theo dõi biến động của các phiên đấu giá.
 */
public class Admin extends User implements AuctionObserver {
    private static final long serialVersionUID = 1L;

    public Admin(String id, String name, String password) {
        super(id, name, password, 0.0);
    }

    @Override
    public String getRole() {
        return "ADMIN";
    }

    @Override
    public void displayInfo() {
        System.out.printf("Admin [ID: %s, Name: %s]%n", getId(), getName());
    }

    @Override
    public void onNewBid(Auction auction, BidTransaction bid) {
        System.out.printf("  [Giam sat Admin] Phien [%s] nhan bid: %.2f tu [%s]%n",
                auction.getId(), bid.getAmount(), bid.getBidderId());
    }

    @Override
    public void onAuctionClosed(Auction auction) {
        System.out.printf("  [Giam sat Admin] Phien [%s] da dong. Gia cuoi: %.2f (Winner: %s)%n",
                auction.getId(), auction.getCurrentPrice(), auction.getHighestBidderId());
    }
}

