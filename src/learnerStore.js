import { reactive } from 'vue';
import { fetchCourses } from './api/index.js';

export const learnerStore = reactive({
  courses: [],
  loading: false,
  loaded: false,
});

// 会话代号：换人登录 / 退出时 +1，在途请求回来发现代号变了就不写回。
let generation = 0;

export const loadLearnerCourses = async (force = false) => {
  if (learnerStore.loaded && !force) return learnerStore.courses;
  const startedAt = generation;
  learnerStore.loading = true;
  try {
    const page = await fetchCourses();
    if (startedAt !== generation) return learnerStore.courses;
    learnerStore.courses.splice(0, learnerStore.courses.length, ...(page?.records || []));
    learnerStore.loaded = true;
  } finally {
    if (startedAt === generation) learnerStore.loading = false;
  }
  return learnerStore.courses;
};

export const resetLearnerStore = () => {
  generation += 1;
  learnerStore.courses.splice(0);
  learnerStore.loading = false;
  learnerStore.loaded = false;
};