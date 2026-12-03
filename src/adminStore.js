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

export const loadDepartments = async () => {
  const page = await fetchAdminDepartments();
  replaceAll(adminStore.departments, page?.records || []);
  return adminStore.departments;
};

export const loadCourses = async () => {
  const page = await fetchAdminCourses();
  replaceAll(adminStore.courses, page?.records || []);
  return adminStore.courses;
};

export const loadExams = async () => {
  const page = await fetchAdminExams();
  replaceAll(adminStore.exams, page?.records || []);
  return adminStore.exams;
};

/** 组卷选题池：只取公共题库（standalone=true），避免把某张卷的副本再复制到另一张卷。 */
export const loadQuestions = async () => {
  const list = await fetchAdminQuestions({ standalone: true });
  replaceAll(adminStore.questions, list || []);
  return adminStore.questions;
};

export const loadUsers = async () => {
  const page = await fetchAdminUsers();
  replaceAll(adminStore.users, page?.records || []);
  return adminStore.users;
};

export const loadLeaves = async () => {
  const page = await fetchAdminLeaves();
  replaceAll(adminStore.leaves, page?.records || []);
  return adminStore.leaves;
};

export const loadCheckins = async () => {
  const page = await fetchAdminCheckins();
  replaceAll(adminStore.checkins, page?.records || []);
  return adminStore.checkins;
};

export const loadCertificates = async () => {
  const page = await fetchAdminCertificates();
  replaceAll(adminStore.certificates, page?.records || []);
  return adminStore.certificates;
};

export const loadAnnouncements = async () => {
  const page = await fetchAdminAnnouncements();
  replaceAll(adminStore.announcements, page?.records || []);
  return adminStore.announcements;
};

export const loadDashboard = async () => {
  adminStore.dashboard = await fetchAdminDashboard();
  return adminStore.dashboard;
};

export const loadAdminStore = async () => {
  if (adminStore.loading) return adminStore;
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
  await Promise.allSettled(tasks.map((task) => task()));
  adminStore.loading = false;
  adminStore.loaded = true;
  return adminStore;
};

export const resetAdminStore = () => {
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
};

/** 某场考试的题目数量：直接取考试列表里后端统计好的 question_count（题库池已不再包含卷面副本）。 */
export const questionCount = (examId) => {
  const exam = adminStore.exams.find(e => String(e.id) === String(examId));
  return Number(exam?.questionCount || 0);
};
