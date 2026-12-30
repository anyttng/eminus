package com.eminus.store;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import org.jspecify.annotations.Nullable;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

final class CellReaders implements AutoCloseable {
    private static final String SELECT_CELL = "SELECT data FROM cells WHERE key = ?";
    private static final int PAGE_CACHE_KIB = 2048;

    private final SQLiteDataSource source;
    private final Deque<Reader> idle = new ConcurrentLinkedDeque<>();
    private final ReentrantReadWriteLock gate = new ReentrantReadWriteLock();

    private boolean isClosed;

    CellReaders(Path file) {
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setCacheSize(-PAGE_CACHE_KIB);
        source = SqliteCellStore.dataSource(file, config);
    }

    byte @Nullable [] readRecord(long key) throws SQLException {
        gate.readLock().lock();
        try {
            if (isClosed) {
                throw new SQLException("The cell store is closed.");
            }

            Reader reader = idle.pollFirst();
            if (reader == null) {
                reader = Reader.open(source);
            }

            byte[] record = readOrClose(reader, key);
            idle.addFirst(reader);
            return record;
        } finally {
            gate.readLock().unlock();
        }
    }

    private static byte @Nullable [] readOrClose(Reader reader, long key) throws SQLException {
        try {
            return reader.readRecord(key);
        } catch (SQLException failure) {
            try {
                reader.close();
            } catch (SQLException unclosed) {
                failure.addSuppressed(unclosed);
            }

            throw failure;
        }
    }

    @Override
    public void close() throws SQLException {
        gate.writeLock().lock();
        try {
            isClosed = true;
            SQLException failure = null;
            Reader reader;
            while ((reader = idle.pollFirst()) != null) {
                try {
                    reader.close();
                } catch (SQLException unclosed) {
                    failure = unclosed;
                }
            }

            if (failure != null) {
                throw failure;
            }
        } finally {
            gate.writeLock().unlock();
        }
    }

    private record Reader(Connection connection, PreparedStatement selectCell) implements AutoCloseable {
        static Reader open(SQLiteDataSource source) throws SQLException {
            Connection connection = source.getConnection();
            try {
                return new Reader(connection, connection.prepareStatement(SELECT_CELL));
            } catch (SQLException failure) {
                connection.close();
                throw failure;
            }
        }

        byte @Nullable [] readRecord(long key) throws SQLException {
            selectCell.setLong(1, key);
            try (ResultSet rows = selectCell.executeQuery()) {
                return rows.next() ? rows.getBytes(1) : null;
            }
        }

        @Override
        public void close() throws SQLException {
            connection.close();
        }
    }
}
