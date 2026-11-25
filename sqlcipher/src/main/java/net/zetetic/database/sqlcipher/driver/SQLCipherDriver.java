package net.zetetic.database.sqlcipher.driver;

import androidx.annotation.NonNull;
import androidx.sqlite.SQLiteConnection;
import androidx.sqlite.SQLiteDriver;

import net.zetetic.database.DatabaseErrorHandler;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook;

public class SQLCipherDriver implements SQLiteDriver {

    private final byte[] passphrase;
    private final SQLiteDatabaseHook hook;
    private final DatabaseErrorHandler handler;
    private final boolean enableWriteAheadLogging;

    public SQLCipherDriver(
            byte[] passphrase,
            SQLiteDatabaseHook hook,
            DatabaseErrorHandler handler){
        this(passphrase, hook, handler, false);
    }

    public SQLCipherDriver(
            byte[] passphrase,
            SQLiteDatabaseHook hook,
            DatabaseErrorHandler handler,
            boolean enableWriteAheadLogging){
        this.passphrase = passphrase;
        this.hook = hook;
        this.handler = handler;
        this.enableWriteAheadLogging = enableWriteAheadLogging;
    }

    @NonNull
    @Override
    public SQLiteConnection open(
            @NonNull String filename) {
        var flags = SQLiteDatabase.CREATE_IF_NECESSARY;
        if(enableWriteAheadLogging){
            flags |= SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING;
        }
        var db = SQLiteDatabase.openDatabase(
                filename,
                passphrase,
                null,
                flags,
                handler,
                hook);
        return new SQLCipherConnection(db);
    }

    @Override
    public boolean hasConnectionPool() {
        return true;
    }
}
