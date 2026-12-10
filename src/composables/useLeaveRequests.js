import { ref } from 'vue';
import { createLeave, fetchLeaves } from '../api/index.js';

const leaveRequests = ref([]);
let loaded = false;
let loadingPromise = null;
// 会话代号：换人登录就 +1，旧请求回来发现代号变了就丢
let generation = 0;

export const loadLeaves = async (force = false) => {
  if (loaded && !force) return leaveRequests.value;
  if (loadingPromise) return loadingPromise;
  const startedAt = generation;
  loadingPromise = fetchLeaves()
    .then((list) => {
      if (startedAt !== generation) return leaveRequests.value;
      leaveRequests.value = list || [];
      loaded = true;
      return leaveRequests.value;
    })
    .finally(() => {
      if (startedAt === generation) loadingPromise = null;
    });
  return loadingPromise;
};

export const resetLeaves = () => {
  generation += 1;
  leaveRequests.value = [];
  loaded = false;
  loadingPromise = null;
};

export const submitLeave = async (payload) => {
  const created = await createLeave(payload);
  await loadLeaves(true);
  return created;
};

export const useLeaveRequests = () => leaveRequests;
