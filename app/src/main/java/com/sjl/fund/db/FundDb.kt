package com.sjl.fund.db

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sjl.core.util.ViewUtils
import com.sjl.fund.db.dao.FundGroupDao
import com.sjl.fund.db.dao.FundGroupRefDao
import com.sjl.fund.db.dao.FundInfoDao
import com.sjl.fund.entity.FundGroup
import com.sjl.fund.entity.FundGroupRef
import com.sjl.fund.entity.FundInfo


/**
 * TODO
 * @author Kelly
 * @version 1.0.0
 * @filename FundDb
 * @time 2021/4/15 17:47
 * @copyright(C) 2021 song
 */

@Database(entities = [
    FundInfo::class,
    FundGroup::class,
    FundGroupRef::class
], version = 6)
abstract class FundDb : RoomDatabase() {

    abstract val fundInfoDao: FundInfoDao
    abstract val fundGroupDao: FundGroupDao
    abstract val fundGroupRefDao: FundGroupRefDao


    companion object {

        @Volatile
        private var instance: FundDb? = null

        fun getInstance() = instance ?: synchronized(FundDb::class.java) {
            instance ?: buildDatabase().also { instance = it }
        }

        private fun buildDatabase(): FundDb = Room.databaseBuilder(ViewUtils.getContext()
                , FundDb::class.java, "fund.db")
                .addMigrations(MIGRATION_1_TO_2, MIGRATION_2_TO_3, MIGRATION_3_TO_4, MIGRATION_4_TO_5, MIGRATION_5_TO_6)
                .allowMainThreadQueries() // 允许主线程执行SQL语句
                .build()
        //https://www.jianshu.com/p/41272f319ae7?utm_campaign=maleskine
        val MIGRATION_1_TO_2: Migration = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("alter table fund_info add column holdFlag INTEGER NOT NULL DEFAULT 1")
                database.execSQL("alter table fund_info add column holdMoney real NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_2_TO_3: Migration = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("alter table fund_info add column fundType INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_3_TO_4: Migration = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("alter table fund_info add column createTime INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_4_TO_5: Migration = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("alter table fund_info add column jzzzl TEXT NOT NULL DEFAULT ''")
            }
        }
        // 5→6 一次到位：只新建分组表和基金-分组关联表，fund_info 主表完全不动。
        // 老数据按原 fundType 灌入关联表，内置分组名称由 FundGroupRepository 惰性补种为“自选/其它”。
        val MIGRATION_5_TO_6: Migration = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS `fund_group` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `sortId` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                database.execSQL("CREATE TABLE IF NOT EXISTS `fund_group_ref` (`fundcode` TEXT NOT NULL, `groupId` INTEGER NOT NULL, `sortId` INTEGER NOT NULL DEFAULT 0, `holdFlag` INTEGER NOT NULL DEFAULT 1, `holdMoney` REAL NOT NULL DEFAULT 0, PRIMARY KEY(`fundcode`, `groupId`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_fund_group_ref_groupId` ON `fund_group_ref` (`groupId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_fund_group_ref_fundcode` ON `fund_group_ref` (`fundcode`)")
                database.execSQL("INSERT OR IGNORE INTO `fund_group_ref` (`fundcode`,`groupId`,`sortId`,`holdFlag`,`holdMoney`) SELECT `fundcode`,`fundType`,`sortId`,`holdFlag`,`holdMoney` FROM `fund_info`")
            }
        }
    }

}