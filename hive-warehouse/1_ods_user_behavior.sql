-- ODS Layer: Raw user behavior logs directly mapping to HDFS JSON files.
CREATE DATABASE IF NOT EXISTS bigdata_warehouse;
USE bigdata_warehouse;

CREATE EXTERNAL TABLE IF NOT EXISTS ods_user_behavior (
    user_id STRING COMMENT 'User ID',
    item_id STRING COMMENT 'Item ID',
    category_id STRING COMMENT 'Category ID',
    behavior STRING COMMENT 'Behavior Type: pv, buy, cart, fav',
    ts BIGINT COMMENT 'Event Timestamp'
)
COMMENT 'User Behavior Raw Logs'
PARTITIONED BY (dt STRING COMMENT 'Date partition yyyy-MM-dd')
ROW FORMAT SERDE 'org.apache.hive.hcatalog.data.JsonSerDe'
STORED AS TEXTFILE
LOCATION '/warehouse/ods/user_behavior';

-- Command to add partition daily:
-- ALTER TABLE ods_user_behavior ADD PARTITION (dt='2023-10-23') LOCATION '/warehouse/ods/user_behavior/2023-10-23';
