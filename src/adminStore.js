import { reactive } from 'vue';
import {
  fetchAdminAnnouncements,
  fetchAdminCertificates,
  fetchAdminCheckins,
  fetchAdminCourses,
  fetchAdminDashboard,
  fetchAdminDepartments,
  fetchAdminExams,
  fetchAdminLeaves,
  fetchAdminQuestions,
  fetchAdminUsers,
} from './api/index.js';

const replaceAll = (target, list) => {
  target.splice(0, target.length, ...(list || []));
};

/** 会话代号，换人登录就加一，在途请求返回后比对，不一致就丢 */
let storeGeneration = 0;

const isStale = (generation) => generation !== storeGeneration;

export const adminStore = reactive({
  dashboard: null,
  departments: [],
  courses: [],
  exams: [],
  questions: [],
  users: [],
  leaves: [],
  checkins: [],
  certificates: [],
  announcements: [],
  loaded: false,
  loading: false,
});

export const loadDepartments = async (generation = storeGeneration) => {
  const page = await fetchAdminDepartments();
  if (isStale(generation)) return adminStore.departments;
  replaceAll(adminStore.departments, page?.records || []);
  return adminStore.departments;
};

export const loadCourses = async (generation = storeGeneration) => {
  const page = await fetchAdminCourses();
  if (isStale(generation)) return adminStore.courses;
  replaceAll(adminStore.courses, page?.records || []);
  return adminStore.courses;
};

export const loadExams = async (generation = storeGeneration) => {
  const page = await fetchAdminExams();
  if (isStale(generation)) return adminStore.exams;
  replaceAll(adminStore.exams, page?.records || []);
  return adminStore.exams;
};

/** 组卷选题池只取公共题库，别把卷面副本再抄一份 */
export const loadQuestions = async (generation = storeGeneration) => {
  const list = await fetchAdminQuestions({ standalone: true });
  if (isStale(generation)) return adminStore.questions;
  replaceAll(adminStore.questions, list || []);
  return adminStore.questions;
};

export const loadUsers = async (generation = storeGeneration) => {
  const page = await fetchAdminUsers();
  if (isStale(generation)) return adminStore.users;
  replaceAll(adminStore.users, page?.records || []);
  return adminStore.users;
};

export const loadLeaves = async (generation = storeGeneration) => {
  const page = await fetchAdminLeaves();
  if (isStale(generation)) return adminStore.leaves;
  replaceAll(adminStore.leaves, page?.records || []);
  return adminStore.leaves;
};

export const loadCheckins = async (generation = storeGeneration) => {
  const page = await fetchAdminCheckins();
  if (isStale(generation)) return adminStore.checkins;
  replaceAll(adminStore.checkins, page?.records || []);
  return adminStore.checkins;
};

export const loadCertificates = async (generation = storeGeneration) => {
  const page = await fetchAdminCertificates();
  if (isStale(generation)) return adminStore.certificates;
  replaceAll(adminStore.certificates, page?.records || []);
  return adminStore.certificates;
};

export const loadAnnouncements = async (generation = storeGeneration) => {
  const page = await fetchAdminAnnouncements();
  if (isStale(generation)) return adminStore.announcements;
  replaceAll(adminStore.announcements, page?.records || []);
  return adminStore.announcements;
};

export const loadDashboard = async (generation = storeGeneration) => {
  const data = await fetchAdminDashboard();
  if (!isStale(generation)) adminStore.dashboard = data;
  return adminStore.dashboard;
};

export const loadAdminStore = async () => {
// 正在加载就复用同一个 Promise，否则调用方会以为数据好了
  if (adminStore.loading && adminStore.loadingPromise) return adminStore.loadingPromise;
  const generation = storeGeneration;
  adminStore.loading = true;
  const tasks = [
    loadDashboard,
    loadDepartments,
    loadCourses,
    loadExams,
    loadQuestions,
    loadUsers,
    loadLeaves,
    loadCheckins,
    loadCertificates,
    loadAnnouncements,
  ];
  adminStore.loadingPromise = (async () => {
    await Promise.allSettled(tasks.map((task) => task(generation)));
    if (!isStale(generation)) {
      adminStore.loading = false;
      adminStore.loaded = true;
    }
    return adminStore;
  })();
  return adminStore.loadingPromise;
};

export const resetAdminStore = () => {
// 换人登录：作废在途请求，清掉 loading
  storeGeneration += 1;
  adminStore.dashboard = null;
  adminStore.departments.splice(0);
  adminStore.courses.splice(0);
  adminStore.exams.splice(0);
  adminStore.questions.splice(0);
  adminStore.users.splice(0);
  adminStore.leaves.splice(0);
  adminStore.checkins.splice(0);
  adminStore.certificates.splice(0);
  adminStore.announcements.splice(0);
  adminStore.loaded = false;
  adminStore.loading = false;
  adminStore.loadingPromise = null;
};

/** 这场考试的题数，直接取后端统计好的 question_count */
export const questionCount = (examId) => {
  const exam = adminStore.exams.find(e => String(e.id) === String(examId));
  return Number(exam?.questionCount || 0);
};
