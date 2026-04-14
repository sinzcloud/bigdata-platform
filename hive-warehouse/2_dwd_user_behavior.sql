-- DWD Layer: Cleaned and structured user behavior data.
USE bigdata_warehouse;

CREATE TABLE IF NOT EXISTS dwd_user_behavior (
    user_id STRING COMMENT 'User ID',
    item_id STRING COMMENT 'Item ID',
    category_id STRING COMMENT 'Category ID',
    behavior STRING COMMENT 'Behavior Type',
    event_time STRING COMMENT 'Format: yyyy-MM-dd HH:mm:ss'
)
COMMENT 'User Behavior Cleaned Data'
PARTITIONED BY (dt STRING COMMENT 'Date partition yyyy-MM-dd')
STORED AS ORC;

-- Data Loading script from ODS
-- INSERT OVERWRITE TABLE dwd_user_behavior PARTITION(dt='2023-10-23')
-- SELECT 
--     user_id,
--     item_id,
--     category_id,
--     behavior,
--     from_unixtime(CAST(ts/1000 AS BIGINT), 'yyyy-MM-dd HH:mm:ss') as event_time
-- FROM ods_user_behavior
-- WHERE dt = '2023-10-23'
--   AND user_id IS NOT NULL 
--   AND item_id IS NOT NULL;
