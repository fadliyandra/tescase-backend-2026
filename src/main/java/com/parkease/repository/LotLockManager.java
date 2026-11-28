package com.parkease.repository;

import org.springframework.stereotype.Component;

import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class LotLockManager {

    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public ReentrantLock getLock(String lotId) {
        return locks.computeIfAbsent(lotId, id -> new ReentrantLock(true));
    }

    public <T> T withLotLock(String lotId, Callable<T> action) throws Exception {
        ReentrantLock lock = getLock(lotId);
        lock.lock();
        try {
            return action.call();
        } finally {
            lock.unlock();
        }
    }

    public void withLotLock(String lotId, Runnable action) {
        ReentrantLock lock = getLock(lotId);
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }
}
