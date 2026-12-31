package com.zenkit.reader.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        ChapterEntity::class,
        ReadingProgressEntity::class,
        BookmarkEntity::class,
        BookGroupEntity::class,
        BookGroupLinkEntity::class,
        CustomFontEntity::class,
        BookSourceEntity::class,
        OnlineChapterEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class ReaderDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun chapterDao(): ChapterDao
    abstract fun progressDao(): ProgressDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun groupDao(): GroupDao
    abstract fun fontDao(): FontDao
    abstract fun sourceDao(): SourceDao
    abstract fun onlineChapterDao(): OnlineChapterDao

    companion object {
        /** v2：章节表新增 EPUB 条目路径列，TXT 旧数据默认为空字符串。 */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chapters ADD COLUMN source TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v3：书签备注列 + 书架分组（分组表、书籍-分组成员关系表）+ 自定义字体表。 */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_groups` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_book_groups_name` ON `book_groups` (`name`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_group_links` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`groupId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `groupId`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`groupId`) REFERENCES `book_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_book_group_links_groupId` ON `book_group_links` (`groupId`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_fonts` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`fileName` TEXT NOT NULL, " +
                        "`format` TEXT NOT NULL, " +
                        "`importedAt` INTEGER NOT NULL)",
                )
            }
        }

        /** v4：books 增加在线书源列；新增书源表与在线章节缓存表。 */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN sourceId INTEGER")
                db.execSQL("ALTER TABLE books ADD COLUMN bookUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_sources` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sourceKey` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`baseUrl` TEXT NOT NULL, " +
                        "`definitionJson` TEXT NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "`builtInDemo` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_book_sources_sourceKey` ON `book_sources` (`sourceKey`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `online_chapters` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`chapterIndex` INTEGER NOT NULL, " +
                        "`url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`charCount` INTEGER NOT NULL, " +
                        "`cachedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`, `chapterIndex`))",
                )
            }
        }

        fun build(context: Context): ReaderDatabase = Room.databaseBuilder(
            context.applicationContext,
            ReaderDatabase::class.java,
            "reader.db",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
    }
}
