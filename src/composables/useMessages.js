import { ref } from 'vue';
import {
  fetchAnnouncement,
  fetchAnnouncementMessages,
  markAllAnnouncementsRead,
} from '../api/index.js';

const messages = ref([]);
let loaded = false;
let loadingPromise = null;
// 会话代号：换人登录 / 退出时 +1，在途请求回来发现代号变了就不再写回，
// 否则上一个账号的未读公告会挂到下一个登录者的角标上。
let generation = 0;

export const loadMessages = async (force = false) => {
  if (loaded && !force) return messages.value;
  if (loadingPromise) return loadingPromise;
  const startedAt = generation;
  loadingPromise = fetchAnnouncementMessages({ page: 1, size: 100 })
    .then((page) => {
      if (startedAt !== generation) return messages.value;
      messages.value = page.records || [];
      loaded = true;
      return messages.value;
    })
    .finally(() => {
      if (startedAt === generation) loadingPromise = null;
    });
  return loadingPromise;
};

export const resetMessages = () => {
  generation += 1;
  messages.value = [];
  loaded = false;
  loadingPromise = null;
};

export const markMessageRead = async (id, isRead = true) => {
  const target = messages.value.find((item) => item.id === id);
  if (!target || target.isRead === isRead) return;
  if (isRead) {

    await fetchAnnouncement(target.numericId ?? target.id);
    target.isRead = true;
  } else {
    target.isRead = false;
  }
};

export const markAllMessagesRead = async () => {
  if (!messages.value.some((item) => !item.isRead)) return 0;
  const count = messages.value.filter((item) => !item.isRead).length;
  await markAllAnnouncementsRead();
  messages.value.forEach((item) => {
    item.isRead = true;
  });
  return count;
};

export const removeMessages = async (ids) => {
  messages.value = messages.value.filter((item) => !ids.includes(item.id));
};

export const useMessages = () => messages;
