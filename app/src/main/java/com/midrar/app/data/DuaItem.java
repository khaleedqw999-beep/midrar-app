package com.midrar.app.data;

public class DuaItem {
    public String id;
    public String text;
    public String category; // رزق / شفاء / تيسير / للوالدين / عام
    public long createdAt;
    public boolean isPinned;
    public boolean isAnswered;
    public long answeredAt;

    public DuaItem() {}

    public DuaItem(String id, String text, String category, long createdAt) {
        this.id = id;
        this.text = text;
        this.category = category;
        this.createdAt = createdAt;
        this.isPinned = false;
        this.isAnswered = false;
        this.answeredAt = 0;
    }
}
