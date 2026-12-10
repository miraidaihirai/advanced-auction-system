package com.auction.ui;

import com.auction.session.ClientSession;

/**
 * Giao diện đánh dấu các Controller cần nhận ClientSession khi ViewManager nạp màn hình.
 */
public interface SessionAware {
    void setClientSession(ClientSession session);

    default void onViewHidden() {
    }

    default void detachSession() {
    }
}


