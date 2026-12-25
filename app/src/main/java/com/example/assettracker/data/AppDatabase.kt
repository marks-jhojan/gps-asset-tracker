package com.example.assettracker.data
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
@Database(entities=[LocationEntity::class,StatusEventEntity::class],version=2,exportSchema=true)
abstract class AppDatabase:RoomDatabase() {
    abstract fun locationDao():LocationDao
    companion object {
        @Volatile private var instance:AppDatabase?=null
        val MIGRATION_1_2=object:Migration(1,2) {
            override fun migrate(db:SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS status_events (uuid TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, payload TEXT NOT NULL, timestamp INTEGER NOT NULL)")
            }
        }
        fun getInstance(c:Context)=instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(c.applicationContext,AppDatabase::class.java,"asset_tracker_db")
                .addMigrations(MIGRATION_1_2).build().also { instance=it }
        }
    }
}
