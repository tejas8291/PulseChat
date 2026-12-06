package com.example.pulsechat;

class UserContact {
    final long id;
    final String name;
    final String contact;
    final String avatar;
    final String status;

    UserContact(long id, String name, String contact, String avatar, String status) {
        this.id = id;
        this.name = name;
        this.contact = contact;
        this.avatar = avatar;
        this.status = status;
    }
}
