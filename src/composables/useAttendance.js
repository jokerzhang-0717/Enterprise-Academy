import { ref } from 'vue';
import {
  checkIn as checkInApi,
  checkOut as checkOutApi,
  fetchTodayCheckin,
} from '../api/index.js';

const isCheckedIn = ref(false);
const isCheckedOut = ref(false);
const checkedInAt = ref('');
const checkedOutAt = ref('');
const attendanceDate = ref('');
const attendanceLoading = ref(false);
// 会话代号：换人登录 / 退出时 +1，在途请求回来发现代号变了就丢弃，
// 否则上一个人的签到状态会显示在下一个人头上。
let generation = 0;

const formatTime = (time) => {
  if (!time) return '';
  if (typeof time === 'string') {
    const match = /^(\d{1,2}):(\d{2})(?::(\d{2}))?/.exec(time);
    if (!match) return time;
    return `${match[1].padStart(2, '0')}:${match[2]}:${(match[3] || '00').padStart(2, '0')}`;
  }

  if (typeof time === 'object' && time !== null) {
    const hours = String(time.hours || 0).padStart(2, '0');
    const minutes = String(time.minutes || 0).padStart(2, '0');
    const seconds = String(time.seconds || 0).padStart(2, '0');
    return `${hours}:${minutes}:${seconds}`;
  }
  return String(time);
};

const applyToday = (data) => {
  isCheckedIn.value = Boolean(data?.checkedIn);
  isCheckedOut.value = Boolean(data?.checkedOut);
  attendanceDate.value = data?.date || '';
  const record = data?.record || {};
  checkedInAt.value = formatTime(record.checkInTime);
  checkedOutAt.value = formatTime(record.checkOutTime);
};

export const loadAttendance = async () => {
  const startedAt = generation;
  attendanceLoading.value = true;
  try {
    const data = await fetchTodayCheckin();
    if (startedAt !== generation) return;
    applyToday(data);
  } finally {
    if (startedAt === generation) attendanceLoading.value = false;
  }
};

export const resetAttendance = () => {
  generation += 1;
  isCheckedIn.value = false;
  isCheckedOut.value = false;
  checkedInAt.value = '';
  checkedOutAt.value = '';
  attendanceDate.value = '';
  attendanceLoading.value = false;
};

export const checkIn = async () => {
  if (isCheckedIn.value) return false;
  const record = await checkInApi();
  isCheckedIn.value = true;
  checkedInAt.value = formatTime(record?.checkInTime);
  isCheckedOut.value = Boolean(record?.checkOutTime);
  checkedOutAt.value = formatTime(record?.checkOutTime);
  return true;
};

export const checkOut = async () => {
  const record = await checkOutApi();
  isCheckedOut.value = true;
  checkedOutAt.value = formatTime(record?.checkOutTime);
  return true;
};

export const useAttendance = () => ({
  isCheckedIn,
  isCheckedOut,
  checkedInAt,
  checkedOutAt,
  attendanceDate,
  attendanceLoading,
  loadAttendance,
  checkIn,
  checkOut,
});
