package net.zetetic.database.sqlcipher.driver;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import android.content.Context;

import androidx.room3.Dao;
import androidx.room3.Database;
import androidx.room3.Entity;
import androidx.room3.Insert;
import androidx.room3.PrimaryKey;
import androidx.room3.Query;
import androidx.room3.Room;
import androidx.room3.RoomDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.zetetic.database.sqlcipher.SQLiteConnection;
import net.zetetic.database.sqlcipher.SQLiteDatabase;
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Locale;

@RunWith(AndroidJUnit4.class)
public class Room3SQLCipherDriverTest {

    private Context context;
    private SQLCipherDriver driver;
    private final byte[] password = "password".getBytes();
    private final String databaseFilename = "users.db";

    @Before
    public void setup(){
        context = ApplicationProvider.getApplicationContext();
        System.loadLibrary("sqlcipher");
        driver = new SQLCipherDriver(
                password,
                null,
                null);
    }

    @Test
    public void shouldTestSQLCipherDriver(){
        var database = Room.databaseBuilder(
            context,
            UserDatabase.class,
            databaseFilename)
        .setDriver(driver)
        .build();
        var dao = database.userDao();
        var name = "Nick Parker";
        dao.insert(new User(1, name));
        var result = dao.get(1);

        Assert.assertNotNull(result);
        Assert.assertEquals(1, result.id);
        Assert.assertEquals(name, result.name);
        database.close();
    }

    @Test
    public void shouldRetrieveCipherVersion(){
        var connection = driver.open(":memory:");
        var stmt = connection.prepare("PRAGMA cipher_version;");
        stmt.step();
        var version = stmt.getText(0);
        Assert.assertEquals("4.20.0 community", version);
        connection.close();
    }

    @Test
    public void shouldNotSwitchJournalModesWhenWalEnabledFromDriver(){
        // prepare db with wal journal mode
        var journalModeQuery = "pragma journal_mode";
        var databaseFile = context.getDatabasePath(databaseFilename);
        var parent = databaseFile.getParentFile();
        if(parent != null){
            parent.mkdirs();
        }
        try (var db = SQLiteDatabase.openOrCreateDatabase(
                databaseFile,
                password,
                null,
                null)) {
            db.enableWriteAheadLogging();
            db.execSQL("create table t1(a,b);");
            db.execSQL("insert into t1(a,b) values(?, ?);",
                    new Object[]{"one for the money", "two for the show"});
        }
        // connect to db via driver with hook
        var modeSeen = new ArrayList<String>();
        var hook = new SQLiteDatabaseHook(){
            @Override
            public void preKey(SQLiteConnection connection) {}
            @Override
            public void postKey(SQLiteConnection connection) {
                modeSeen.add(connection.executeForString(journalModeQuery, null, null));
            }
        };
        driver = new SQLCipherDriver(
                password,
                hook,
                null,
                true);
        androidx.sqlite.SQLiteStatement stmt;
        var resetNeeded = true;
        try (var connection = driver.open(context.getDatabasePath(databaseFilename).getAbsolutePath())) {
            // check journal mode in postKey
            assertThat(modeSeen.get(0).toLowerCase(Locale.ROOT), is("wal"));
            // check journal mode after open
            stmt = connection.prepare(journalModeQuery);
            if(stmt.step()){
                var mode = stmt.getText(0);
                resetNeeded = !"wal".equals(mode.toLowerCase(Locale.ROOT));
            }
            assertThat("journal mode was changed, reset needed", resetNeeded, is(false));
        }
    }

    @Entity
    public static class User {
        @PrimaryKey
        public long id;
        public String name;

        public User(long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    @Dao
    public interface UserDao {
        @Insert
        void insert(User user);

        @Query("SELECT * FROM User WHERE id = :id")
        User get(long id);
    }

    @Database(
    entities = {User.class},
    version = 1
    )
    public abstract static class UserDatabase extends RoomDatabase {
        public abstract UserDao userDao();
    }
}
