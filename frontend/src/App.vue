<template>
  <div class="dashboard-container">
    <header class="header">
      <div class="title-section">
        <div class="logo-pulse"></div>
        <h1>实时大数据监控平台</h1>
      </div>
      <div class="simulator-panel">
        <button @click="simulateLoad" :disabled="isSimulating" class="btn primary">
          {{ isSimulating ? '数据发送中...' : '启动模拟流量' }}
        </button>
      </div>
    </header>

    <main class="main-content">
      <!-- 实时流控板块 (Flink + Redis) -->
      <div class="realtime-wrapper">
        <div class="card metrics-card">
          <div class="metric-item">
            <h3>实时 PV (Page View)</h3>
            <p class="metric-value">{{ realtimePv }}</p>
          </div>
          <div class="metric-item">
            <h3>实时 UV (Unique Visitor)</h3>
            <p class="metric-value highlight-uv">{{ realtimeUv }}</p>
          </div>
        </div>

        <div class="card chart-card">
          <h3>每分钟流量趋势</h3>
          <div ref="chartRef" class="chart"></div>
        </div>
      </div>

      <!-- 离线数仓板块 (Hive + JDBC) -->
      <div class="card offline-card">
        <div class="offline-header">
          <div class="title-wrap">
            <svg class="icon" viewBox="0 0 24 24" width="24" height="24"><path fill="currentColor" d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2m-7 9h-2V7h-2v5H6v2h2v5h2v-5h2v-2h-2zm4 5h-2V7h2v10z"/></svg>
            <h3>昨日离线精细报表 (T-1)</h3>
          </div>
          <div class="offline-date-picker">
            <label for="offline-date-select">选择日期</label>
            <select id="offline-date-select"
                    v-model="selectedOfflineDate"
                    @change="fetchOfflineMetrics(selectedOfflineDate)"
                    :disabled="offlineSampleDates.length === 0">
              <option v-for="dt in offlineSampleDates" :key="dt" :value="dt">{{ dt }}</option>
            </select>
          </div>
          <span class="offline-date">{{ offlineDate }}</span>
        </div>
        
        <div class="offline-metrics-grid" v-if="!offlineLoading">
          <div class="offline-metric-item">
            <span class="label">总浏览量 (PV)</span>
            <span class="value">{{ offlineData.pv }}</span>
          </div>
          <div class="offline-metric-item">
            <span class="label">独立访客 (UV)</span>
            <span class="value">{{ offlineData.uv }}</span>
          </div>
          <div class="offline-metric-item">
            <span class="label">总加购数</span>
            <span class="value">{{ offlineData.cart_count }}</span>
          </div>
          <div class="offline-metric-item highlight">
            <span class="label">总购买完成</span>
            <span class="value">{{ offlineData.buy_count }}</span>
          </div>
        </div>
        <div v-else class="loading-state">
          <div class="spinner"></div>
          <span>Connecting to Hive Data Warehouse...</span>
        </div>

        <div class="offline-chart-container" v-show="!offlineLoading">
          <div ref="offlineChartRef" class="offline-chart"></div>
        </div>
      </div>
      <div class="card hbase-card">
        <div class="hbase-header">
          <div class="title-wrap">
            <svg class="icon" viewBox="0 0 24 24" width="24" height="24" aria-hidden="true">
              <path fill="currentColor" d="M4 5h16v14H4zM7 4h10l3 3v14H4V7z"/>
            </svg>
            <h3>HBase 锚点指标 (T-1)</h3>
          </div>
          <span class="hbase-date">{{ hbaseDate }}</span>
        </div>

        <div v-if="hbaseLoading" class="loading-state">
          <div class="spinner"></div>
          <span>Fetching HBase metrics...</span>
        </div>

        <div v-else>
          <div class="hbase-metrics-grid">
            <div class="hbase-metric-item">
              <span class="label">HBase PV</span>
              <span class="value">{{ hbaseMetrics.pv }}</span>
            </div>
            <div class="hbase-metric-item">
              <span class="label">HBase UV</span>
              <span class="value">{{ hbaseMetrics.uv }}</span>
            </div>
            <div class="hbase-metric-item">
              <span class="label">HBase Cart</span>
              <span class="value">{{ hbaseMetrics.cart_count }}</span>
            </div>
            <div class="hbase-metric-item">
              <span class="label">HBase Buy</span>
              <span class="value">{{ hbaseMetrics.buy_count }}</span>
            </div>
          </div>
          <p class="hbase-note" v-if="hbaseMessage">{{ hbaseMessage }}</p>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import axios from 'axios'
import * as echarts from 'echarts'

// --- State: Realtime ---
const realtimePv = ref(0)
const realtimeUv = ref(0)
const isSimulating = ref(false)
let simulationInterval = null
let fetchInterval = null
const chartRef = ref(null)
let myChart = null

const timeData = ref([])
const pvData = ref([])
const uvData = ref([])

// --- State: Offline ---
const offlineData = ref({ pv: 0, uv: 0, cart_count: 0, buy_count: 0 })
const offlineDate = ref('Loading...')
const offlineLoading = ref(true)
const offlineChartRef = ref(null)
let offlineChart = null
const offlineSampleDates = ref([])
const selectedOfflineDate = ref('')

const hbaseMetrics = ref({ pv: 0, uv: 0, cart_count: 0, buy_count: 0 })
const hbaseDate = ref('Loading...')
const hbaseLoading = ref(true)
const hbaseMessage = ref('')

onMounted(() => {
  initRealtimeChart()
  startFetchingMetrics()
  fetchOfflineSampleList()
})

onUnmounted(() => {
  stopSimulating()
  if (fetchInterval) clearInterval(fetchInterval)
  if (myChart) myChart.dispose()
  if (offlineChart) offlineChart.dispose()
})

const generateUserId = () => 'user_' + Math.floor(Math.random() * 1000)

// 模拟发送数据到后台 Data Collector
const simulateLoad = () => {
  isSimulating.value = true
  simulationInterval = setInterval(() => {
    const behaviors = ['pv', 'pv', 'pv', 'cart', 'buy']
    const randomBehavior = behaviors[Math.floor(Math.random() * behaviors.length)]

    axios.post('http://localhost:8080/api/logs/collect', {
      userId: generateUserId(),
      itemId: 'item_' + Math.floor(Math.random() * 10),
      categoryId: 'cat_1',
      behavior: randomBehavior,
      timestamp: Date.now()
    }).catch(err => console.error("Data Collector Error: ", err.message))
  }, 100)
}

const stopSimulating = () => {
  isSimulating.value = false
  if (simulationInterval) clearInterval(simulationInterval)
}

// 轮询查询此时的 Redis 指标 (Data Service)
const startFetchingMetrics = () => {
  fetchInterval = setInterval(async () => {
    try {
      const now = new Date()
      now.setSeconds(0, 0)
      now.setMinutes(now.getMinutes() + 1)
      const targetTimestamp = now.getTime()

      const { data } = await axios.get(`http://localhost:9090/api/dashboard/realtime-metrics?timestamp=${targetTimestamp}`)
      realtimePv.value = data.realtime_pv || 0
      realtimeUv.value = data.realtime_uv || 0

      updateRealtimeChart(new Date().toLocaleTimeString(), realtimePv.value, realtimeUv.value)
    } catch (err) {
      console.error("Data Service Error: ", err.message)
    }
  }, 2000)
}

const getDefaultDate = () => {
  const yesterday = new Date()
  yesterday.setDate(yesterday.getDate() - 1)
  return yesterday.toISOString().split('T')[0]
}

const fetchHBaseMetrics = async (date) => {
  const targetDate = date || getDefaultDate()
  hbaseLoading.value = true
  hbaseMessage.value = ''
  hbaseMetrics.value = { pv: 0, uv: 0, cart_count: 0, buy_count: 0 }
  try {
    const { data } = await axios.get(`http://localhost:9090/api/dashboard/hbase-metrics?date=${targetDate}`)
    hbaseMetrics.value = {
      pv: data.pv || 0,
      uv: data.uv || 0,
      buy_count: data.buy_count || 0,
      cart_count: data.cart_count || 0
    }
    hbaseDate.value = targetDate
    hbaseMessage.value = data.message || ''
  } catch (err) {
    console.error("HBase Metrics Error: ", err.message)
    hbaseMessage.value = 'Unable to reach HBase metrics service.'
  } finally {
    hbaseLoading.value = false
  }
}

const fetchOfflineSampleList = async () => {
  try {
    const { data } = await axios.get('http://localhost:9090/api/dashboard/offline-sample')
    offlineSampleDates.value = data.map(item => item.dt)
    if (!selectedOfflineDate.value) {
      selectedOfflineDate.value = offlineSampleDates.value[0] || getDefaultDate()
    }
    await fetchOfflineMetrics(selectedOfflineDate.value)
  } catch (err) {
    console.error("Offline Sample Load Error: ", err.message)
    fetchOfflineMetrics(getDefaultDate())
  }
}

const fetchOfflineMetrics = async (date) => {
  const targetDate = date || getDefaultDate()
  try {
    offlineLoading.value = true
    const { data } = await axios.get(`http://localhost:9090/api/dashboard/offline-metrics?date=${targetDate}`)
    offlineData.value = data
    offlineDate.value = targetDate
    initOfflineChart()
  } catch (err) {
    console.error("Offline Data Service Error: ", err.message)
  } finally {
    offlineLoading.value = false
    await fetchHBaseMetrics(targetDate)
  }
}

// 查询 Hive JDBC 暴露的离线天级指标
// const fetchOfflineMetrics = async () => {
//   try {
//     offlineLoading.value = true
//     const { data } = await axios.get('http://localhost:9090/api/dashboard/offline-metrics')
//     offlineData.value = data
    
//     // Calculate yesterday's date for display
//     const yesterday = new Date()
//     yesterday.setDate(yesterday.getDate() - 1)
//     offlineDate.value = yesterday.toISOString().split('T')[0]
    
//     initOfflineChart()
//   } catch (err) {
//     console.error("Offline Data Service Error: ", err.message)
//   } finally {
//     offlineLoading.value = false
//   }
// }

const initRealtimeChart = () => {
  myChart = echarts.init(chartRef.value)
  myChart.setOption({
    tooltip: { trigger: 'axis', backgroundColor: 'rgba(255, 255, 255, 0.9)' },
    legend: { data: ['PV', 'UV'], top: 0 },
    grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
    xAxis: { type: 'category', boundaryGap: false, data: timeData.value },
    yAxis: { type: 'value' },
    series: [
      { 
        name: 'PV', type: 'line', smooth: true, data: pvData.value,
        lineStyle: { width: 3, color: '#1890ff' },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(24,144,255,0.3)' },
            { offset: 1, color: 'rgba(24,144,255,0.0)' }
          ])
        }
      },
      { 
        name: 'UV', type: 'line', smooth: true, data: uvData.value,
        lineStyle: { width: 3, color: '#52c41a' }
      }
    ]
  })
}

const updateRealtimeChart = (time, pv, uv) => {
  if (timeData.value.length > 20) {
    timeData.value.shift()
    pvData.value.shift()
    uvData.value.shift()
  }
  
  if(timeData.value[timeData.value.length-1] !== time) {
     timeData.value.push(time)
     pvData.value.push(pv)
     uvData.value.push(uv)
  } else {
     pvData.value[pvData.value.length-1] = pv
     uvData.value[uvData.value.length-1] = uv
  }
  
  myChart.setOption({
    xAxis: { data: timeData.value },
    series: [ { data: pvData.value }, { data: uvData.value } ]
  })
}

const initOfflineChart = () => {
  if (offlineChartRef.value) {
    offlineChart = echarts.init(offlineChartRef.value)
    const barValues = [
      offlineData.value.pv,
      offlineData.value.uv,
      offlineData.value.cart_count,
      offlineData.value.buy_count
    ]
    const maxValue = Math.max(...barValues, 1)
    offlineChart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: params => {
          const item = params[0]
          return `${item.name}<br/>${Number(item.value).toLocaleString()}`
        }
      },
      grid: { left: '3%', right: '4%', bottom: '8%', containLabel: true },
      xAxis: {
        type: 'category',
        data: ['浏览量 (PV)', '访客数 (UV)', '加购数 (Cart)', '购买完成 (Buy)'],
        axisLabel: { color: '#7d7d7d', fontSize: 13 }
      },
      yAxis: {
        type: 'value',
        max: maxValue * 1.25,
        splitLine: {
          lineStyle: { type: 'dashed', color: '#ebedf3' }
        },
        axisLine: { show: false },
        axisTick: { show: false }
      },
      series: [
        {
          name: '指标',
          type: 'bar',
          barWidth: '42%',
          data: [
            { value: offlineData.value.pv, itemStyle: { color: '#7ec7ff' } },
            { value: offlineData.value.uv, itemStyle: { color: '#58d7ff' } },
            { value: offlineData.value.cart_count, itemStyle: { color: '#4090ff' } },
            { value: offlineData.value.buy_count, itemStyle: { color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [{ offset: 0, color: '#c37feb' }, { offset: 1, color: '#6b2ed1' }]) } }
          ],
          label: {
            show: true,
            position: 'top',
            fontWeight: 600,
            fontSize: 15,
            color: '#1b1b1b'
          }
        }
      ]
    })
  }
}
</script>

<style scoped>
@import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;600;800&display=swap');

.dashboard-container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px;
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
  color: #333;
}

.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 30px;
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(10px);
  padding: 20px 30px;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0,0,0,0.04);
}

.title-section {
  display: flex;
  align-items: center;
  gap: 15px;
}

.logo-pulse {
  width: 12px;
  height: 12px;
  background: #52c41a;
  border-radius: 50%;
  box-shadow: 0 0 0 0 rgba(82, 196, 26, 0.7);
  animation: pulse 2s infinite;
}

@keyframes pulse {
  0% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(82, 196, 26, 0.7); }
  70% { transform: scale(1); box-shadow: 0 0 0 10px rgba(82, 196, 26, 0); }
  100% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(82, 196, 26, 0); }
}

.header h1 {
  font-size: 26px;
  font-weight: 800;
  margin: 0;
  background: linear-gradient(90deg, #1f4037 0%, #99f2c8 100%);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}

.btn {
  padding: 10px 24px;
  border: none;
  border-radius: 6px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.3s cubic-bezier(0.25, 0.8, 0.25, 1);
}

.btn.primary {
  background: linear-gradient(135deg, #1890ff 0%, #096dd9 100%);
  color: white;
  box-shadow: 0 4px 15px rgba(24, 144, 255, 0.3);
}

.btn.primary:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 6px 20px rgba(24, 144, 255, 0.4);
}

.btn.primary:disabled {
  background: #bfbfbf;
  box-shadow: none;
  cursor: not-allowed;
}

.main-content {
  display: flex;
  flex-direction: column;
  gap: 25px;
}

.card {
  background: white;
  border-radius: 12px;
  padding: 24px;
  box-shadow: 0 4px 20px rgba(0,0,0,0.03);
}

.metrics-card {
  display: flex;
  gap: 40px;
  margin-bottom: 25px;
}

.metric-item h3 {
  font-size: 14px;
  text-transform: uppercase;
  letter-spacing: 1px;
  color: #8c8c8c;
  margin: 0 0 8px 0;
}

.metric-value {
  font-size: 52px;
  font-weight: 800;
  color: #1890ff;
  margin: 0;
  line-height: 1;
}

.highlight-uv {
  color: #52c41a;
}

.chart-card {
  height: auto;
}

.chart {
  width: 100%;
  height: 350px;
  margin-top: 10px;
}

/* Offline Card Rich Aesthetics */
.offline-card {
  background: linear-gradient(135deg, #ffffff 0%, #f4f7fe 100%);
  border-top: 4px solid #722ed1;
  position: relative;
  overflow: hidden;
  margin-top: 10px;
}

.offline-card::before {
  content: '';
  position: absolute;
  top: -50px; right: -50px;
  width: 250px; height: 250px;
  background: radial-gradient(circle, rgba(114,46,209,0.08) 0%, rgba(255,255,255,0) 70%);
  border-radius: 50%;
  pointer-events: none;
}

.offline-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  position: relative;
  z-index: 1;
}

.offline-date-picker {
  display: flex;
  align-items: center;
  gap: 8px;
}

.offline-date-picker label {
  font-size: 12px;
  color: #7f7f7f;
}

.offline-date-picker select {
  border: 1px solid rgba(47,84,235,0.2);
  border-radius: 999px;
  background: white;
  padding: 6px 14px;
  font-weight: 600;
  color: #1f237d;
  outline: none;
  transition: box-shadow 0.2s ease;
}

.offline-date-picker select:focus {
  box-shadow: 0 0 0 4px rgba(47, 84, 235, 0.2);
}

.title-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #722ed1;
}

.offline-header h3 {
  font-size: 22px;
  font-weight: 800;
  background: linear-gradient(90deg, #2f54eb, #722ed1);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  margin: 0;
}

.offline-date {
  background: #f0f5ff;
  color: #2f54eb;
  padding: 6px 16px;
  border-radius: 20px;
  font-size: 14px;
  font-weight: 800;
  box-shadow: inset 0 0 0 1px rgba(47, 84, 235, 0.2);
}

.offline-metrics-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
  margin-top: 25px;
  position: relative;
  z-index: 1;
}

.offline-metric-item {
  background: rgba(255, 255, 255, 0.8);
  backdrop-filter: blur(10px);
  padding: 24px;
  border-radius: 12px;
  box-shadow: 0 4px 15px rgba(0,0,0,0.02);
  display: flex;
  flex-direction: column;
  transition: transform 0.3s cubic-bezier(0.175, 0.885, 0.32, 1.275), box-shadow 0.3s ease;
  border: 1px solid rgba(255,255,255,0.5);
}

.offline-metric-item:hover {
  transform: translateY(-5px);
  box-shadow: 0 10px 25px rgba(114,46,209,0.1);
}

.offline-metric-item .label {
  font-size: 15px;
  font-weight: 600;
  color: #8c8c8c;
  margin-bottom: 12px;
}

.offline-metric-item .value {
  font-size: 38px;
  font-weight: 800;
  color: #262626;
  line-height: 1;
}

.offline-metric-item.highlight .value {
  background: linear-gradient(90deg, #722ed1, #eb2f96);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}

.loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 200px;
  color: #8c8c8c;
  font-weight: 600;
}

.spinner {
  width: 40px;
  height: 40px;
  border: 4px solid rgba(114,46,209,0.1);
  border-top-color: #722ed1;
  border-radius: 50%;
  animation: spin 1s linear infinite;
  margin-bottom: 16px;
}

@keyframes spin { 100% { transform: rotate(360deg); } }

.offline-chart-container {
  margin-top: 30px;
  position: relative;
  z-index: 1;
}

.offline-chart {
  width: 100%;
  height: 300px;
}

.hbase-card {
  border: 1px solid rgba(114, 46, 209, 0.18);
  background: linear-gradient(135deg, #ffffff 0%, #f3f6ff 100%);
}

.hbase-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 18px;
}

.hbase-header .icon {
  color: #722ed1;
}

.hbase-header h3 {
  margin: 0;
  font-size: 20px;
  color: #2f54eb;
}

.hbase-date {
  background: #f0f5ff;
  color: #1d39c4;
  padding: 6px 14px;
  border-radius: 18px;
  font-weight: 700;
  box-shadow: inset 0 0 0 1px rgba(47,84,235,0.15);
}

.hbase-metrics-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.hbase-metric-item {
  background: rgba(255, 255, 255, 0.85);
  padding: 20px;
  border-radius: 12px;
  border: 1px solid rgba(114, 46, 209, 0.1);
  box-shadow: 0 8px 20px rgba(18, 33, 64, 0.07);
  display: flex;
  flex-direction: column;
}

.hbase-metric-item .label {
  font-size: 12px;
  color: #7d7d7d;
  text-transform: uppercase;
  letter-spacing: 0.1em;
}

.hbase-metric-item .value {
  font-size: 32px;
  font-weight: 800;
  color: #1f237d;
  margin-top: 6px;
}

.hbase-note {
  margin-top: 20px;
  font-size: 14px;
  color: #8c8c8c;
  font-weight: 600;
}
</style>
