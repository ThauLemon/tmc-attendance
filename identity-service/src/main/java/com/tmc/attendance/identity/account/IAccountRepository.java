package com.tmc.attendance.identity.account;

import java.util.List;
import java.util.Optional;

/** Lưu trữ tài khoản. Cài đặt: JdbcAccountRepository (PostgreSQL); test dùng bản trong bộ nhớ. */
public interface IAccountRepository {

    Optional<Account> findByUsername(String username);

    /** Thêm các tài khoản chưa có; tài khoản đã tồn tại thì giữ nguyên. */
    void insertIfAbsent(List<Account> accounts);

    long count();
}
