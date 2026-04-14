-- DWS Layer: Aggregated daily metrics for fast querying/reporting.
USE bigdata_warehouse;

CREATE TABLE IF NOT EXISTS dws_traffic_summary_1d (
    pv BIGINT COMMENT 'Total Page Views',
    uv BIGINT COMMENT 'Total Unique Visitors',
    buy_count BIGINT COMMENT 'Total Purchases',
    cart_count BIGINT COMMENT 'Total Add to Carts'
)
COMMENT 'Daily Traffic Summary'
PARTITIONED BY (dt STRING COMMENT 'Date partition yyyy-MM-dd')
STORED AS ORC;

-- Data Loading script from DWD
-- INSERT OVERWRITE TABLE dws_traffic_summary_1d PARTITION(dt='2023-10-23')
-- SELECT
--     sum(case when behavior='pv' then 1 else 0 end) as pv,
--     count(distinct case when behavior='pv' then user_id else null end) as uv,
--     sum(case when behavior='buy' then 1 else 0 end) as buy_count,
--     sum(case when behavior='cart' then 1 else 0 end) as cart_count
-- FROM dwd_user_behavior
-- WHERE dt = '2023-10-23';
