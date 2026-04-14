USE bigdata_warehouse;
SET hivevar:etl_date=${etl_date};

-- Step 1: build the DWD layer from the ODS JSON files for the configured date
INSERT OVERWRITE TABLE dwd_user_behavior PARTITION (dt='${etl_date}')
SELECT
    user_id,
    item_id,
    category_id,
    behavior,
    from_unixtime(CAST(ts/1000 AS BIGINT), 'yyyy-MM-dd HH:mm:ss') as event_time
FROM ods_user_behavior
WHERE dt = '${etl_date}'
  AND user_id IS NOT NULL
  AND item_id IS NOT NULL;

-- Step 2: roll the cleaned data into the DWS daily summary table
INSERT OVERWRITE TABLE dws_traffic_summary_1d PARTITION (dt='${etl_date}')
SELECT
    sum(case when behavior='pv' then 1 else 0 end) as pv,
    count(distinct case when behavior='pv' then user_id else null end) as uv,
    sum(case when behavior='buy' then 1 else 0 end) as buy_count,
    sum(case when behavior='cart' then 1 else 0 end) as cart_count
FROM dwd_user_behavior
WHERE dt = '${etl_date}';
