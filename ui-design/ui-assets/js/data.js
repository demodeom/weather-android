/* 云境天气 · 演示数据层
 * 数据结构对齐 docs/msn_weather_api_analysis.md 中的 MSN 天气 overview 响应：
 * current / forecast.days[].daily / hourly / nowcasting / 生活指数 等。
 * 说明：以下为与接口字段一致的静态演示数据（示例定位：广州天河），Android 版将由网络层替换。
 */
(function () {
  'use strict';

  const ICON_FILES = {
    'partly-sunny': 'partly-sunny.svg',
    'mostly-sunny': 'mostly-sunny.svg',
    'partly-cloudy': 'partly-cloudy.svg',
    'mostly-cloudy': 'mostly-cloudy.svg',
    'cloudy': 'cloudy.svg',
    'sunny': 'sunny.svg',
    'clear-night': 'clear-night.svg',
    'mostly-clear-night': 'mostly-clear-night.svg',
    'mostly-cloudy-night': 'mostly-cloudy-night.svg',
    'partly-cloudy-night': 'partly-cloudy-night.svg',
    'light-rain': 'light-rain.svg',
    'rain': 'rain.svg',
    'showers': 'showers.svg',
    'showers-night': 'showers-night.svg',
    'thunder': 'thunder.svg',
    'light-snow': 'light-snow.svg',
    'heavy-snow': 'heavy-snow.svg',
    'fog': 'fog.svg',
    'windy': 'windy.svg',
    'haze': 'haze.svg'
  };
  function iconPath(key) { return 'ui-assets/icons/' + (ICON_FILES[key] || ICON_FILES['partly-sunny']); }

  const ICON_CAPS = {
    'partly-sunny': '大部晴朗', 'mostly-sunny': '晴间多云', 'partly-cloudy': '局部多云', 'mostly-cloudy': '多云',
    'cloudy': '阴', 'sunny': '晴', 'clear-night': '晴朗', 'mostly-clear-night': '大部晴朗',
    'mostly-cloudy-night': '多云', 'partly-cloudy-night': '局部多云', 'light-rain': '小雨', 'rain': '中雨',
    'showers': '阵雨', 'showers-night': '阵雨', 'thunder': '雷阵雨', 'light-snow': '小雪', 'heavy-snow': '大雪',
    'fog': '雾', 'windy': '大风', 'haze': '霾'
  };
  const SUMMARY = {
    '晴': '阳光充足，适合户外活动。',
    '大部晴朗': '大部分地区天气晴朗，体感舒适。',
    '晴间多云': '阳光与云层交替，体感舒适。',
    '局部多云': '云量时多时少，部分时段可见阳光。',
    '多云': '云量较多，部分时段可见阳光。',
    '阴': '天空阴沉，云层较厚。',
    '小雨': '有小雨，出门请携带雨具。',
    '中雨': '有中雨，注意防范路面积水。',
    '阵雨': '局地有阵雨，注意短时降水。',
    '雷阵雨': '有雷阵雨，注意防雷避险。',
    '小雪': '有小雪，路面湿滑，注意保暖。',
    '大雪': '有大雪，减少外出，注意防寒防滑。'
  };
  const NIGHT_CAP = { '晴': '晴朗', '大部晴朗': '以晴为主', '晴间多云': '多云', '局部多云': '局部多云', '多云': '多云', '阴': '阴', '小雨': '小雨', '中雨': '中雨', '阵雨': '阵雨', '小雪': '小雪', '大雪': '大雪' };

  const HOUR_ICON_RULES = {
    sunny: { day: ['mostly-sunny', 'mostly-sunny', 'sunny', 'sunny', 'sunny', 'partly-sunny'], night: ['mostly-clear-night', 'clear-night'] },
    partly: { day: ['partly-cloudy', 'mostly-cloudy', 'partly-cloudy', 'mostly-sunny', 'partly-cloudy'], night: ['mostly-cloudy-night', 'partly-cloudy-night'] },
    clear: { day: ['sunny', 'sunny', 'mostly-sunny'], night: ['clear-night', 'clear-night', 'mostly-clear-night'] },
    cloudy: { day: ['mostly-cloudy', 'cloudy', 'mostly-cloudy'], night: ['mostly-cloudy-night', 'cloudy'] },
    rain: { day: ['light-rain', 'light-rain', 'rain', 'showers'], night: ['showers-night', 'light-rain'] },
    snow: { day: ['light-snow', 'heavy-snow', 'light-snow'], night: ['light-snow', 'heavy-snow'] }
  };
  const RAIN_SET = ['light-rain', 'rain', 'showers', 'showers-night', 'thunder'];
  const SNOW_SET = ['light-snow', 'heavy-snow', 'snow'];

  const LIFE_SETS = {
    sunny: [
      { icon: 'shirt', name: '穿衣', level: '舒适', desc: '薄长袖或衬衫' },
      { icon: 'umbrella', name: '雨伞', level: '无需带伞', desc: '降水概率低' },
      { icon: 'sun', name: '紫外线', level: '中等', desc: '注意补水防晒' },
      { icon: 'pulse', name: '运动', level: '适宜', desc: '适合户外运动' },
      { icon: 'car', name: '洗车', level: '较适宜', desc: '未来 24h 少雨' },
      { icon: 'heart', name: '感冒', level: '少发', desc: '昼夜温差较大' }
    ],
    partly: [
      { icon: 'shirt', name: '穿衣', level: '舒适', desc: '短袖或薄长袖' },
      { icon: 'umbrella', name: '雨伞', level: '无需带伞', desc: '降水概率低' },
      { icon: 'sun', name: '紫外线', level: '中等', desc: '外出注意防晒' },
      { icon: 'pulse', name: '运动', level: '适宜', desc: '适合户外运动' },
      { icon: 'car', name: '洗车', level: '适宜', desc: '天气较好' },
      { icon: 'heart', name: '感冒', level: '少发', desc: '气温较为平稳' }
    ],
    clear: [
      { icon: 'shirt', name: '穿衣', level: '寒冷', desc: '羽绒服等冬装' },
      { icon: 'umbrella', name: '雨伞', level: '无需带伞', desc: '无降水天气' },
      { icon: 'sun', name: '紫外线', level: '较弱', desc: '适当涂抹防晒' },
      { icon: 'pulse', name: '运动', level: '较适宜', desc: '注意防寒保暖' },
      { icon: 'car', name: '洗车', level: '适宜', desc: '天气晴朗' },
      { icon: 'heart', name: '感冒', level: '易发', desc: '干燥温差较大' }
    ],
    cloudy: [
      { icon: 'shirt', name: '穿衣', level: '偏凉', desc: '外套加针织衫' },
      { icon: 'umbrella', name: '雨伞', level: '建议携带', desc: '局地零星小雨' },
      { icon: 'sun', name: '紫外线', level: '最弱', desc: '无需特别防护' },
      { icon: 'pulse', name: '运动', level: '较适宜', desc: '户外慢跑不错' },
      { icon: 'car', name: '洗车', level: '不宜', desc: '可能有零星小雨' },
      { icon: 'heart', name: '感冒', level: '较易发', desc: '注意添衣保暖' }
    ],
    rain: [
      { icon: 'shirt', name: '穿衣', level: '偏凉', desc: '外套加针织衫' },
      { icon: 'umbrella', name: '雨伞', level: '建议带伞', desc: '有降水天气' },
      { icon: 'sun', name: '紫外线', level: '最弱', desc: '无需特别防护' },
      { icon: 'pulse', name: '运动', level: '较不宜', desc: '建议室内运动' },
      { icon: 'car', name: '洗车', level: '不宜', desc: '预计有降水' },
      { icon: 'heart', name: '感冒', level: '较易发', desc: '注意防潮保暖' }
    ],
    snow: [
      { icon: 'shirt', name: '穿衣', level: '寒冷', desc: '厚羽绒服出行' },
      { icon: 'umbrella', name: '雨伞', level: '建议带伞', desc: '降雪天气' },
      { icon: 'sun', name: '紫外线', level: '最弱', desc: '雪面反射注意' },
      { icon: 'pulse', name: '运动', level: '较不宜', desc: '路面湿滑' },
      { icon: 'car', name: '洗车', level: '不宜', desc: '有降雪天气' },
      { icon: 'heart', name: '感冒', level: '易发', desc: '严寒注意保暖' }
    ]
  };

  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const pad2 = n => (n < 10 ? '0' + n : '' + n);
  const TODAY = new Date(2026, 11, 24);
  const NOW_HOUR = 14;
  const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
  function addDays(base, n) { return new Date(base.getFullYear(), base.getMonth(), base.getDate() + n); }
  function uvDescFor(uv) { return uv <= 2 ? '最弱' : uv <= 4 ? '弱' : uv <= 6 ? '中等' : uv <= 9 ? '强' : '很强'; }
  function aqiTone(v) {
    if (v <= 50) return { bg: 'rgba(110,231,168,.22)', bd: 'rgba(110,231,168,.38)', fg: '#8df2bd' };
    if (v <= 100) return { bg: 'rgba(255,210,94,.22)', bd: 'rgba(255,210,94,.42)', fg: '#ffe08a' };
    if (v <= 150) return { bg: 'rgba(255,159,90,.24)', bd: 'rgba(255,159,90,.45)', fg: '#ffc08f' };
    if (v <= 200) return { bg: 'rgba(255,107,107,.24)', bd: 'rgba(255,107,107,.45)', fg: '#ffa3a3' };
    return { bg: 'rgba(192,132,252,.24)', bd: 'rgba(192,132,252,.45)', fg: '#d8b4fe' };
  }

  /* ------------------------- 城市天气定义（演示数据） ------------------------- */
  const CITY_DEFS = [
    {
      id: 'guangzhou', name: '广州', sub: '天河 · 广东', region: '广东省 广州市 天河区', py: 'guangzhou gz', theme: 'sunny', icon: 'partly-sunny',
      current: { temp: 20, feels: 21, cap: '大部晴朗', rh: 72, dew: 15, windDir: 346, windLabel: '西北风', windSpd: 6, windGust: 11, uv: 5, uvDesc: '中等', vis: 30, baro: 1019, cloud: 19, aqi: 45, aqiLevel: '优', pollutant: 'PM10 43 μg/m³', aqiDesc: '空气质量令人满意，适合户外活动' },
      nowcast: '至少 2 小时内没有降水',
      today: { hi: 21, lo: 14, precipDay: 1, precipNight: 6, dayCap: '大部晴朗', nightCap: '以晴为主', daySummary: '大部分地区天气晴朗。', nightSummary: '大部分地区天气晴朗。' },
      daily: [
        [21, 14, '大部晴朗', 'partly-sunny', 10], [22, 15, '晴间多云', 'mostly-sunny', 10], [20, 13, '多云', 'mostly-cloudy', 20],
        [18, 11, '小雨', 'light-rain', 70], [19, 12, '阵雨', 'showers', 55], [21, 13, '多云', 'partly-cloudy', 20],
        [22, 14, '晴', 'sunny', 5], [23, 15, '晴', 'sunny', 5], [22, 14, '晴间多云', 'mostly-sunny', 10], [20, 13, '多云', 'mostly-cloudy', 20]
      ]
    },
    {
      id: 'shenzhen', name: '深圳', sub: '南山 · 广东', region: '广东省 深圳市 南山区', py: 'shenzhen sz', theme: 'partly', icon: 'partly-cloudy',
      current: { temp: 24, feels: 25, cap: '多云', rh: 68, dew: 17, windDir: 125, windLabel: '东南风', windSpd: 12, windGust: 21, uv: 4, uvDesc: '弱', vis: 24, baro: 1016, cloud: 58, aqi: 38, aqiLevel: '优', pollutant: 'PM2.5 26 μg/m³', aqiDesc: '空气质量令人满意，适合户外活动' },
      nowcast: '未来 2 小时以多云为主，无明显降水',
      today: { hi: 26, lo: 19, precipDay: 10, precipNight: 10, dayCap: '多云', nightCap: '多云', daySummary: '云量较多，部分时段可见阳光。', nightSummary: '夜间以多云为主，体感舒适。' },
      daily: [
        [26, 19, '多云', 'partly-cloudy', 20], [27, 20, '晴间多云', 'mostly-sunny', 10], [26, 20, '多云', 'mostly-cloudy', 20],
        [25, 19, '阵雨', 'showers', 60], [24, 18, '中雨', 'rain', 75], [25, 19, '多云', 'partly-cloudy', 25],
        [26, 20, '晴间多云', 'mostly-sunny', 10], [27, 21, '晴', 'sunny', 5], [27, 21, '晴', 'sunny', 5], [26, 20, '多云', 'mostly-cloudy', 20]
      ]
    },
    {
      id: 'shanghai', name: '上海', sub: '浦东 · 上海', region: '上海市 浦东新区', py: 'shanghai sh', theme: 'rain', icon: 'light-rain',
      current: { temp: 12, feels: 10, cap: '小雨', rh: 86, dew: 10, windDir: 70, windLabel: '东北风', windSpd: 18, windGust: 29, uv: 2, uvDesc: '弱', vis: 9, baro: 1012, cloud: 92, aqi: 62, aqiLevel: '良', pollutant: 'PM2.5 44 μg/m³', aqiDesc: '空气质量可接受，敏感人群减少长时间户外活动' },
      nowcast: '预计 30 分钟后雨势减弱',
      today: { hi: 14, lo: 8, precipDay: 80, precipNight: 70, dayCap: '小雨', nightCap: '小雨', daySummary: '全市有小雨，出行请携带雨具。', nightSummary: '夜间小雨持续，注意路面湿滑。' },
      daily: [
        [14, 8, '小雨', 'light-rain', 80], [13, 7, '小雨', 'light-rain', 70], [12, 6, '阴', 'cloudy', 30],
        [11, 5, '多云', 'mostly-cloudy', 20], [13, 6, '晴间多云', 'mostly-sunny', 10], [14, 7, '多云', 'partly-cloudy', 15],
        [15, 8, '晴', 'sunny', 5], [14, 8, '多云', 'mostly-cloudy', 20], [12, 6, '小雨', 'light-rain', 65], [13, 7, '多云', 'partly-cloudy', 20]
      ]
    },
    {
      id: 'beijing', name: '北京', sub: '朝阳 · 北京', region: '北京市 朝阳区', py: 'beijing bj', theme: 'clear', icon: 'sunny',
      current: { temp: -2, feels: -6, cap: '晴', rh: 24, dew: -17, windDir: 315, windLabel: '西北风', windSpd: 14, windGust: 26, uv: 2, uvDesc: '弱', vis: 28, baro: 1026, cloud: 8, aqi: 55, aqiLevel: '良', pollutant: 'PM10 52 μg/m³', aqiDesc: '空气质量可接受，敏感人群适当减少户外活动' },
      nowcast: '未来 2 小时晴朗干燥，无降水',
      today: { hi: 3, lo: -8, precipDay: 0, precipNight: 0, dayCap: '晴', nightCap: '晴朗', daySummary: '阳光充足，空气干燥，注意补水。', nightSummary: '夜间晴朗，气温较低，注意保暖。' },
      daily: [
        [3, -8, '晴', 'sunny', 0], [2, -9, '晴', 'sunny', 0], [-1, -6, '小雪', 'light-snow', 60],
        [1, -8, '多云', 'partly-cloudy', 10], [4, -7, '晴', 'sunny', 0], [5, -6, '晴', 'sunny', 0],
        [3, -7, '晴间多云', 'mostly-sunny', 5], [2, -8, '多云', 'mostly-cloudy', 10], [1, -9, '晴', 'sunny', 0], [3, -7, '晴', 'sunny', 0]
      ]
    },
    {
      id: 'chengdu', name: '成都', sub: '锦江 · 四川', region: '四川省 成都市 锦江区', py: 'chengdu cd', theme: 'cloudy', icon: 'cloudy',
      current: { temp: 9, feels: 8, cap: '阴', rh: 81, dew: 6, windDir: 20, windLabel: '北风', windSpd: 5, windGust: 9, uv: 1, uvDesc: '最弱', vis: 12, baro: 1020, cloud: 96, aqi: 78, aqiLevel: '良', pollutant: 'PM2.5 57 μg/m³', aqiDesc: '空气质量可接受，敏感人群减少长时间户外活动' },
      nowcast: '未来 2 小时阴天，局地有零星小雨',
      today: { hi: 11, lo: 6, precipDay: 30, precipNight: 20, dayCap: '阴', nightCap: '阴', daySummary: '天空阴沉，云层较厚，体感偏凉。', nightSummary: '夜间阴天为主，局地有零星小雨。' },
      daily: [
        [11, 6, '阴', 'cloudy', 30], [10, 6, '阴', 'cloudy', 30], [9, 5, '小雨', 'light-rain', 65],
        [10, 4, '阴', 'cloudy', 30], [12, 5, '多云', 'mostly-cloudy', 20], [13, 6, '多云', 'partly-cloudy', 15],
        [12, 6, '阴', 'cloudy', 25], [11, 5, '小雨', 'light-rain', 60], [10, 4, '阴', 'cloudy', 30], [12, 5, '多云', 'mostly-cloudy', 20]
      ]
    },
    {
      id: 'harbin', name: '哈尔滨', sub: '道里 · 黑龙江', region: '黑龙江省 哈尔滨市 道里区', py: 'harbin haerbin heb', theme: 'snow', icon: 'light-snow',
      current: { temp: -15, feels: -22, cap: '小雪', rh: 76, dew: -18, windDir: 280, windLabel: '西风', windSpd: 16, windGust: 28, uv: 1, uvDesc: '最弱', vis: 6, baro: 1030, cloud: 88, aqi: 35, aqiLevel: '优', pollutant: 'PM2.5 24 μg/m³', aqiDesc: '空气质量令人满意，适合室内通风' },
      nowcast: '预计 40 分钟后有小雪',
      today: { hi: -11, lo: -22, precipDay: 70, precipNight: 60, dayCap: '小雪', nightCap: '小雪', daySummary: '有小雪，路面湿滑，外出注意防寒防滑。', nightSummary: '夜间小雪持续，气温进一步下降。' },
      daily: [
        [-11, -22, '小雪', 'light-snow', 70], [-13, -24, '大雪', 'heavy-snow', 85], [-14, -25, '多云', 'mostly-cloudy', 20],
        [-12, -22, '晴', 'sunny', 5], [-10, -19, '晴间多云', 'mostly-sunny', 10], [-9, -18, '多云', 'partly-cloudy', 15],
        [-12, -21, '小雪', 'light-snow', 60], [-14, -24, '小雪', 'light-snow', 65], [-13, -23, '多云', 'mostly-cloudy', 20], [-11, -21, '晴', 'sunny', 5]
      ]
    },
    {
      id: 'hangzhou', name: '杭州', sub: '西湖 · 浙江', region: '浙江省 杭州市 西湖区', py: 'hangzhou hz', theme: 'partly', icon: 'mostly-sunny',
      current: { temp: 16, feels: 16, cap: '晴间多云', rh: 64, dew: 9, windDir: 150, windLabel: '东南风', windSpd: 9, windGust: 16, uv: 4, uvDesc: '弱', vis: 22, baro: 1018, cloud: 35, aqi: 52, aqiLevel: '良', pollutant: 'PM2.5 36 μg/m³', aqiDesc: '空气质量可接受，敏感人群适当减少户外活动' },
      nowcast: '至少 2 小时内没有降水',
      today: { hi: 18, lo: 10, precipDay: 10, precipNight: 10, dayCap: '晴间多云', nightCap: '多云', daySummary: '阳光与云层交替，体感舒适。', nightSummary: '夜间云量增多，气温平稳。' },
      daily: [
        [18, 10, '晴间多云', 'mostly-sunny', 10], [19, 11, '晴', 'sunny', 5], [17, 10, '多云', 'partly-cloudy', 20],
        [16, 9, '小雨', 'light-rain', 65], [17, 10, '多云', 'mostly-cloudy', 25], [18, 11, '晴间多云', 'mostly-sunny', 10],
        [20, 12, '晴', 'sunny', 5], [19, 11, '多云', 'partly-cloudy', 15], [17, 10, '阴', 'cloudy', 25], [16, 9, '小雨', 'light-rain', 60]
      ]
    },
    {
      id: 'neixiang', name: '内乡县', sub: '南阳 · 河南', region: '河南省 南阳市 内乡县', py: 'neixiang nx', theme: 'cloudy', icon: 'mostly-cloudy',
      current: { temp: 11, feels: 10, cap: '多云', rh: 60, dew: 3, windDir: 90, windLabel: '东风', windSpd: 8, windGust: 14, uv: 3, uvDesc: '弱', vis: 18, baro: 1021, cloud: 72, aqi: 68, aqiLevel: '良', pollutant: 'PM2.5 49 μg/m³', aqiDesc: '空气质量可接受，敏感人群适当减少户外活动' },
      nowcast: '至少 2 小时内没有降水',
      today: { hi: 13, lo: 4, precipDay: 20, precipNight: 15, dayCap: '多云', nightCap: '多云', daySummary: '云量较多，午后可见阳光。', nightSummary: '夜间多云，气温较低。' },
      daily: [
        [13, 4, '多云', 'mostly-cloudy', 20], [12, 3, '多云', 'partly-cloudy', 15], [10, 2, '小雨', 'light-rain', 60],
        [9, 1, '阴', 'cloudy', 30], [11, 2, '多云', 'mostly-cloudy', 20], [13, 4, '晴间多云', 'mostly-sunny', 10],
        [14, 5, '晴', 'sunny', 5], [13, 4, '多云', 'partly-cloudy', 15], [11, 3, '阴', 'cloudy', 25], [10, 2, '小雨', 'light-rain', 55]
      ]
    },
    {
      id: 'tokyo', name: '东京', sub: '涩谷 · 日本', region: '日本 东京都 涩谷区', py: 'tokyo dj dongjing', theme: 'clear', icon: 'sunny',
      current: { temp: 9, feels: 7, cap: '晴', rh: 48, dew: -2, windDir: 340, windLabel: '西北风', windSpd: 11, windGust: 19, uv: 2, uvDesc: '弱', vis: 26, baro: 1024, cloud: 15, aqi: 30, aqiLevel: '优', pollutant: 'PM2.5 18 μg/m³', aqiDesc: '空气质量令人满意，适合户外活动' },
      nowcast: '未来 2 小时晴朗，无降水',
      today: { hi: 11, lo: 4, precipDay: 0, precipNight: 0, dayCap: '晴', nightCap: '晴朗', daySummary: '晴朗干燥，能见度良好。', nightSummary: '夜间晴朗，气温下降，注意添衣。' },
      daily: [
        [11, 4, '晴', 'sunny', 0], [12, 5, '晴', 'sunny', 0], [10, 4, '晴间多云', 'mostly-sunny', 10],
        [9, 3, '多云', 'partly-cloudy', 15], [8, 2, '小雨', 'light-rain', 60], [10, 3, '晴', 'sunny', 5],
        [11, 4, '晴', 'sunny', 0], [12, 5, '多云', 'mostly-cloudy', 15], [11, 5, '晴间多云', 'mostly-sunny', 10], [10, 4, '晴', 'sunny', 0]
      ]
    },
    {
      id: 'london', name: '伦敦', sub: '伦敦 · 英国', region: '英国 英格兰 伦敦', py: 'london ld lun', theme: 'rain', icon: 'showers',
      current: { temp: 7, feels: 4, cap: '阵雨', rh: 88, dew: 5, windDir: 240, windLabel: '西南风', windSpd: 22, windGust: 36, uv: 0, uvDesc: '最弱', vis: 10, baro: 1008, cloud: 85, aqi: 28, aqiLevel: '优', pollutant: 'PM2.5 16 μg/m³', aqiDesc: '空气质量令人满意，适合户外活动' },
      nowcast: '预计 20 分钟后有阵雨',
      today: { hi: 9, lo: 4, precipDay: 70, precipNight: 60, dayCap: '阵雨', nightCap: '阵雨', daySummary: '有阵雨，风力较大，出门请携带雨具。', nightSummary: '夜间阵雨为主，注意防风保暖。' },
      daily: [
        [9, 4, '阵雨', 'showers', 70], [8, 3, '小雨', 'light-rain', 65], [7, 2, '阴', 'cloudy', 30],
        [8, 3, '多云', 'mostly-cloudy', 25], [9, 4, '小雨', 'light-rain', 60], [8, 3, '多云', 'partly-cloudy', 20],
        [7, 2, '阴', 'cloudy', 30], [9, 3, '晴间多云', 'mostly-sunny', 10], [10, 4, '多云', 'partly-cloudy', 20], [8, 3, '小雨', 'light-rain', 60]
      ]
    }
  ];

  const RH_J = [0, -3, 2, -5, -2, 3, 1, -2, 0, 2];
  const UV_J = [0, 1, 0, -1, -1, 0, 1, 1, 0, -1];
  const VIS_J = [0, 2, 0, -3, -2, 0, 2, 0, -1, -2];
  const BARO_J = [0, 0, 1, -2, -3, -1, 1, 2, 1, 0];
  const WIND_J = [0, -1, 0, 3, 5, 2, -1, 0, 1, 3];
  const diurnal = h => (1 + Math.cos((h - 14) / 24 * Math.PI * 2)) / 2;

  function hourIconFor(def, day, isDay, h, dayIdx) {
    if (day.precip >= 50) {
      if (RAIN_SET.indexOf(day.icon) !== -1) return isDay ? (dayIdx % 2 ? 'rain' : (day.icon === 'showers' ? 'showers' : 'light-rain')) : 'showers-night';
      if (SNOW_SET.indexOf(day.icon) !== -1) return (h % 2 ? 'light-snow' : 'heavy-snow');
      if (day.icon === 'cloudy' || day.icon === 'mostly-cloudy') return isDay ? 'mostly-cloudy' : 'mostly-cloudy-night';
      if (day.icon === 'mostly-sunny') return isDay ? 'mostly-sunny' : 'mostly-clear-night';
    }
    if (SNOW_SET.indexOf(day.icon) !== -1) return isDay ? (day.icon === 'heavy-snow' ? 'heavy-snow' : 'light-snow') : 'light-snow';
    const rules = HOUR_ICON_RULES[def.theme] || HOUR_ICON_RULES.sunny;
    const list = isDay ? rules.day : rules.night;
    return list[(Math.floor(h / 4) + dayIdx) % list.length];
  }

  function hydrate(def) {
    const c = def.current;
    const daily = def.daily.map(function (row, i) {
      const hi = row[0], lo = row[1], cap = i === 0 ? def.today.dayCap : row[2];
      const icon = row[3], precip = row[4];
      const date = addDays(TODAY, i);
      const uv = i === 0 ? c.uv : clamp(c.uv + UV_J[i] + (icon === 'sunny' ? 1 : (RAIN_SET.indexOf(icon) !== -1 ? -1 : 0)), 0, 11);
      const rainAmount = precip >= 50 ? (Math.round(precip * 0.12 * 10) / 10).toFixed(1) : (precip >= 20 ? (Math.round(precip * 0.04 * 10) / 10).toFixed(1) : '0.0');
      return {
        index: i,
        date: date,
        label: i === 0 ? '今天' : (i === 1 ? '明天' : WEEKDAYS[date.getDay()]),
        dateLabel: (date.getMonth() + 1) + '/' + date.getDate(),
        mdLabel: (date.getMonth() + 1) + '月' + date.getDate() + '日',
        weekday: '周' + ['日', '一', '二', '三', '四', '五', '六'][date.getDay()],
        cap: cap, icon: icon, hi: hi, lo: lo, precip: precip,
        dayCap: def.today.dayCap && i === 0 ? def.today.dayCap : cap,
        nightCap: i === 0 ? def.today.nightCap : (NIGHT_CAP[cap] || cap),
        daySummary: i === 0 ? def.today.daySummary : (SUMMARY[cap] || cap + '，气温 ' + lo + '~' + hi + '°C。'),
        nightSummary: i === 0 ? def.today.nightSummary : ('夜间' + (NIGHT_CAP[cap] || cap) + '，最低气温 ' + lo + '°C。'),
        rh: i === 0 ? c.rh : clamp(Math.round(c.rh + RH_J[i] + (precip > 40 ? 6 : -3)), 20, 98),
        uv: uv, uvDesc: i === 0 ? c.uvDesc : uvDescFor(uv),
        vis: i === 0 ? c.vis : clamp(c.vis + VIS_J[i], 3, 40),
        baro: i === 0 ? c.baro : c.baro + BARO_J[i],
        windMax: i === 0 ? c.windGust : clamp(c.windGust + WIND_J[i], 4, 60),
        precipDay: i === 0 ? def.today.precipDay : clamp(precip + 2, 0, 100),
        precipNight: i === 0 ? def.today.precipNight : clamp(Math.round(precip * 0.8), 0, 100),
        rainAmount: rainAmount
      };
    });

    const hourly = [];
    for (let k = 0; k < 24; k++) {
      const total = NOW_HOUR + k;
      const dayIdx = Math.min(Math.floor(total / 24), daily.length - 1);
      const h = total % 24;
      const day = daily[dayIdx];
      const isDay = h >= 6 && h < 18;
      let temp = day.lo + (day.hi - day.lo) * diurnal(h);
      if (k === 0) temp = c.temp;
      const icon = k === 0 ? def.icon : hourIconFor(def, day, isDay, h, dayIdx);
      let pop = day.precip;
      if (pop > 0) pop = clamp(Math.round(pop * (0.82 + 0.2 * Math.sin(h * 0.7 + dayIdx)) / 5) * 5, 0, 100);
      const rh = clamp(Math.round(day.rh + (isDay ? -4 : 6) + Math.sin(k / 2.2) * 3), 20, 98);
      const windSpd = Math.max(1, Math.round(c.windSpd * (0.78 + 0.28 * Math.sin(k / 3 + 1))));
      hourly.push({
        idx: k, hour: h, dayIdx: dayIdx,
        timeLabel: k === 0 ? '现在' : (h + '时'),
        fullLabel: pad2(h) + ':00',
        temp: Math.round(temp),
        icon: icon,
        cap: k === 0 ? c.cap : (ICON_CAPS[icon] || day.cap),
        precip: pop, rh: rh, windSpd: windSpd
      });
    }

    return {
      id: def.id, name: def.name, sub: def.sub, region: def.region, py: def.py,
      theme: def.theme, icon: def.icon, current: c, nowcast: def.nowcast, today: def.today,
      daily: daily, hourly: hourly, life: LIFE_SETS[def.theme] || LIFE_SETS.sunny,
      weather: c.cap
    };
  }

  const cities = {};
  const cityIds = [];
  CITY_DEFS.forEach(function (def) { const c = hydrate(def); cities[c.id] = c; cityIds.push(c.id); });

  window.WeatherData = {
    TODAY: TODAY, NOW_HOUR: NOW_HOUR, ICONS: ICON_FILES, iconPath: iconPath,
    cities: cities, cityIds: cityIds, aqiTone: aqiTone, uvDescFor: uvDescFor, clamp: clamp
  };
})();
