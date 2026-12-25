package com.example.assettracker.data
import androidx.room.Entity
import androidx.room.PrimaryKey
@Entity(tableName="status_events")
data class StatusEventEntity(@PrimaryKey val uuid:String,val type:String,val payload:String,val timestamp:Long)
