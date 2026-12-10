
import { ApiError, getRefreshToken, http } from './client.js';
import {
  adaptAdminAnnouncement,
  adaptAdminCertificate,
  adaptAdminCheckin,
  adaptAdminCourse,
  adaptAdminDepartment,
  adaptAdminEvaluation,
  adaptAdminExam,
  adaptAnnouncementMessage,
  adaptCertificate,
  adaptCourse,
  adaptExamAssignment,
  adaptExamMetrics,
  adaptExamPaper,
  adaptExamQuestion,
  adaptExamSession,
  adaptLeave,
  adaptPastExam,
  adaptUser,
} from './adapters.js';

/** 管理端列表一次拿够的分页尺寸，后端 maxLimit 是 200 */
const ADMIN_LIST_SIZE = 200;

/** 管理端列表统一入口：先取第一页，total 更大就补齐剩余页 */
const fetchAdminList = async (path, params, adapt) => {
  const request = (page) =>
    http.get(path, { page, size: ADMIN_LIST_SIZE, ...params }).then((data) => ({
      ...data,
      records: (data?.records || []).map(adapt),
    }));
  const first = await request(1);
  const total = Number(first?.total ?? first?.records?.length ?? 0);
  const loaded = first?.records?.length || 0;
  if (total <= loaded || loaded === 0) return first;
  const pageCount = Math.ceil(total / ADMIN_LIST_SIZE);
  const rest = await Promise.all(
    Array.from({ length: pageCount - 1 }, (_, index) => request(index + 2)),
  );
  return { ...first, records: [...first.records, ...rest.flatMap((page) => page.records || [])] };
};

export const login = async (employeeNo, password) => {
  const data = await http.post('/auth/login', { employeeNo, password }, { auth: false });
  return {
    ...data,
    user: adaptUser(data?.user),
  };
};

export const register = (payload) =>
  http.post('/auth/register', payload, { auth: false }).then(adaptUser);

export const fetchMe = () => http.get('/auth/me').then(adaptUser);

// 改密后端会换一整套令牌，旧令牌立即失效
export const changePassword = (oldPassword, newPassword) =>
  http.put('/auth/password', { oldPassword, newPassword }).then((data) => ({
    ...data,
    user: adaptUser(data?.user),
  }));

export const logoutApi = () =>
  http.post('/auth/logout', { refreshToken: getRefreshToken() });

export const fetchProfile = () => http.get('/profile').then(adaptUser);

export const updateProfile = (payload) => http.put('/profile', payload).then(adaptUser);

export const fetchDashboard = () => http.get('/dashboard');

export const fetchCourses = (params = {}) =>
  http.get('/courses', { page: 1, size: 100, ...params }).then((page) => ({
    ...page,
    records: (page?.records || []).map(adaptCourse),
  }));

export const fetchCourse = (id) => http.get(`/courses/${id}`).then(adaptCourse);

export const saveLessonProgress = (courseId, lessonId, payload) =>
  http.post(`/courses/${courseId}/lessons/${lessonId}/progress`, payload);

export const startStudySession = (courseId, lessonId, sessionId) =>
  http.post(`/courses/${courseId}/lessons/${lessonId}/study-sessions`, { sessionId });

export const heartbeatStudySession = (sessionId) =>
  http.post(`/study-sessions/${sessionId}/heartbeat`);

export const stopStudySession = (sessionId) =>
  http.post(`/study-sessions/${sessionId}/stop`);

export const fetchExams = () =>
  http.get('/exams').then((data) => ({
    ...(data || {}),
    assignments: (data?.assignments || []).map(adaptExamAssignment),
    metrics: adaptExamMetrics(data?.metrics),
    past: (data?.past || []).map(adaptPastExam),
  }));

export const fetchExamPaper = (id) => http.get(`/exams/${id}/paper`).then(adaptExamPaper);

export const startExam = (id) => http.post(`/exams/${id}/start`).then(adaptExamSession);

export const fetchAttempt = (attemptId) =>
  http.get(`/exams/attempts/${attemptId}`).then(adaptExamSession);

export const saveExamAnswer = (attemptId, payload) =>
  http.post(`/exams/attempts/${attemptId}/answers`, payload);

export const submitExam = (attemptId) =>
  http.post(`/exams/attempts/${attemptId}/submit`).then(adaptExamSession);

export const fetchLeaves = () => http.get('/leaves').then((list) => (list || []).map(adaptLeave));

export const createLeave = (payload) => http.post('/leaves', payload);

export const fetchTodayCheckin = () => http.get('/checkins/today');

export const checkIn = () => http.post('/checkins/check-in');

export const checkOut = () => http.post('/checkins/check-out');

export const fetchMyCertificates = () =>
  http.get('/certificates/my').then((list) => (list || []).map(adaptCertificate));

export const fetchAnnouncement = (id) => http.get(`/announcements/${id}`);

export const markAllAnnouncementsRead = () => http.put('/announcements/read-all', {});

export const fetchAnnouncementMessages = (params = { page: 1, size: 100 }) =>
  http.get('/announcements', params).then((page) => ({
    ...page,
    records: (page?.records || []).map(adaptAnnouncementMessage),
  }));

export const fetchAdminDashboard = () => http.get('/admin/dashboard');

export const fetchAdminUsers = (params = {}) =>
  fetchAdminList('/admin/users', params, adaptUser);

export const createAdminUser = (payload) => http.post('/admin/users', payload);

export const updateAdminUser = (id, payload) => http.put(`/admin/users/${id}`, payload);

export const deleteAdminUser = (id) => http.delete(`/admin/users/${id}`);

export const updateAdminUserStatus = (id, accountStatus) =>
  http.put(`/admin/users/${id}/status`, { accountStatus });

// 不传密码时后端生成一次性口令，响应里回一次 tempPassword
export const resetAdminUserPassword = (id) =>
  http.post(`/admin/users/${id}/reset-password`, {});

export const fetchAdminDepartments = (params = {}) =>
  fetchAdminList('/admin/departments', params, adaptAdminDepartment);

export const createAdminDepartment = (payload) => http.post('/admin/departments', payload);

export const updateAdminDepartment = (id, payload) => http.put(`/admin/departments/${id}`, payload);

export const deleteAdminDepartment = (id) => http.delete(`/admin/departments/${id}`);

export const updateAdminDepartmentStatus = (id, status) =>
  http.put(`/admin/departments/${id}/status`, { status });

export const fetchAdminCourses = (params = {}) =>
  fetchAdminList('/admin/courses', params, adaptAdminCourse);

export const fetchAdminCourseCategories = () => http.get('/admin/course-categories');

export const createAdminCourseCategory = (label) =>
  http.post('/admin/course-categories', { label });

export const fetchAdminInstructors = () => http.get('/admin/instructors');

export const createAdminInstructor = (payload) => http.post('/admin/instructors', payload);

export const fetchAdminCourse = (id) => http.get(`/admin/courses/${id}`).then(adaptAdminCourse);

export const createAdminCourse = (payload) => http.post('/admin/courses', payload);

export const updateAdminCourse = (id, payload) => http.put(`/admin/courses/${id}`, payload);

export const deleteAdminCourse = (id) => http.delete(`/admin/courses/${id}`);

export const updateAdminCourseStatus = (id, status) =>
  http.put(`/admin/courses/${id}/status`, { status });

export const createAdminLesson = (courseId, payload) =>
  http.post(`/admin/courses/${courseId}/lessons`, payload);

export const updateAdminLesson = (courseId, lessonId, payload) =>
  http.put(`/admin/courses/${courseId}/lessons/${lessonId}`, payload);

export const deleteAdminLesson = (courseId, lessonId) =>
  http.delete(`/admin/courses/${courseId}/lessons/${lessonId}`);

export const fetchAdminExams = (params = {}) =>
  fetchAdminList('/admin/exams', params, adaptAdminExam);

export const fetchAdminExam = (id) => http.get(`/admin/exams/${id}`).then(adaptAdminExam);

export const createAdminExam = (payload) => http.post('/admin/exams', payload);

export const updateAdminExam = (id, payload) => http.put(`/admin/exams/${id}`, payload);

export const deleteAdminExam = (id) => http.delete(`/admin/exams/${id}`);

export const updateAdminExamStatus = (id, status) =>
  http.put(`/admin/exams/${id}/status`, { status });

/** 自动抽题：按题型数量随机组卷，后端补满 100 分 */
export const autoAssembleAdminExam = (id, payload) =>
  http.post(`/admin/exams/${id}/auto-assemble`, payload);

export const fetchAdminExamAttempts = (params = {}) =>
  fetchAdminList('/admin/exam-attempts', params, (item) => item);

export const fetchAdminExamAttempt = (id) => http.get(`/admin/exam-attempts/${id}`);

export const gradeAdminExamAttempt = (id, payload) =>
  http.post(`/admin/exam-attempts/${id}/grade`, payload);

/** 题库查询参数归一化，别让字符串 id 退化成 query */
const questionsQuery = (params) => {
  if (params === undefined || params === null) return {};
  if (typeof params === 'number') return { examId: params };
  if (typeof params === 'string') {
    const trimmed = params.trim();
    if (!trimmed) return {};
    return /^\d+$/.test(trimmed) ? { examId: Number(trimmed) } : {};
  }
  return params;
};

export const fetchAdminQuestions = (params = {}) => {
  const query = questionsQuery(params);
  return http.get('/admin/questions', query).then((data) => {
    const list = Array.isArray(data) ? data : (data?.records || []);
    return list.map(adaptExamQuestion);
  });
};

/** 题库各题型数量 */
export const fetchAdminQuestionStats = (params = {}) =>
  http.get('/admin/questions/stats', params);

/** 题库分页查询，返回 total、page、size、records */
export const fetchAdminQuestionsPage = (params = {}) => {
  const query = questionsQuery(params);
  return http.get('/admin/questions', query).then((data) => {
    if (Array.isArray(data)) {
      const records = data.map(adaptExamQuestion);
      return { total: records.length, page: 1, size: records.length, records };
    }
    return {
      total: Number(data?.total || 0),
      page: Number(data?.page || 1),
      size: Number(data?.size || 0),
      records: (data?.records || []).map(adaptExamQuestion),
    };
  });
};

export const createAdminQuestion = (payload) => http.post('/admin/questions', payload);

export const updateAdminQuestion = (id, payload) => http.put(`/admin/questions/${id}`, payload);

export const fetchAdminQuestion = (id) => http.get(`/admin/questions/${id}`);

export const deleteAdminQuestion = (id) => http.delete(`/admin/questions/${id}`);

/** 这道题被哪些卷面引用 */
export const fetchAdminQuestionReferences = (id) =>
  http.get(`/admin/questions/${id}/references`);

/** 把题库题的改动同步到未发布的卷面副本 */
export const syncAdminQuestion = (id) => http.post(`/admin/questions/${id}/sync`, {});

export const fetchAdminLeaves = (params = {}) =>
  fetchAdminList('/admin/leaves', params, adaptLeave);

const LEAVE_STATUS_CODES = { pending: 1, approved: 2, rejected: 3 };

export const approveAdminLeave = (id, status, remark = '') =>
  http.put(`/admin/leaves/${id}/approve`, {
    status: LEAVE_STATUS_CODES[status] ?? status,
    remark,
  });

export const fetchAdminCheckins = (params = {}) =>
  fetchAdminList('/admin/checkins', params, adaptAdminCheckin);

// 区间导出，一次取整月签到明细
export const fetchAdminCheckinRange = (params = {}) =>
  http.get('/admin/checkins/range', params)
    .then((data) => (Array.isArray(data) ? data : (data?.records || [])).map(adaptAdminCheckin));

export const createAdminCheckin = (payload) => http.post('/admin/checkins', payload);

export const updateAdminCheckin = (id, payload) => http.put(`/admin/checkins/${id}`, payload);

export const fetchAdminCertificates = (params = {}) =>
  fetchAdminList('/admin/certificates', params, adaptAdminCertificate);

export const fetchAdminCertificateTemplates = () =>
  http.get('/admin/certificates/templates');

export const createAdminCertificateTemplate = (payload) =>
  http.post('/admin/certificates/templates', payload);

export const updateAdminCertificateTemplate = (id, payload) =>
  http.put(`/admin/certificates/templates/${id}`, payload);

export const issueAdminCertificate = (payload) => http.post('/admin/certificates', payload);

export const updateAdminCertificate = (id, payload) =>
  http.put(`/admin/certificates/${id}`, payload);

export const deleteAdminCertificate = (id) => http.delete(`/admin/certificates/${id}`);

export const updateAdminCertificateStatus = (id, status) =>
  http.put(`/admin/certificates/${id}/status`, { status });

export const fetchAdminAnnouncements = (params = {}) =>
  fetchAdminList('/admin/announcements', params, adaptAdminAnnouncement);

export const createAdminAnnouncement = (payload) => http.post('/admin/announcements', payload);

export const updateAdminAnnouncement = (id, payload) =>
  http.put(`/admin/announcements/${id}`, payload);

export const deleteAdminAnnouncement = (id) => http.delete(`/admin/announcements/${id}`);

export const updateAdminAnnouncementStatus = (id, status) =>
  http.put(`/admin/announcements/${id}/status`, { status });

export const toggleAdminAnnouncementTop = (id, isTop) =>
  http.put(`/admin/announcements/${id}/top`, { isTop });

/**
 * 本机/MinIO 的绝对地址转成同源相对路径，外部图床的地址原样保留。
 * 之前不分青红皂白地砍掉协议和域名，外链头像会变成 /photo-xxx 这种站内 404。
 */
export const normalizeFileUrl = (url) =>
  (url || '').replace(/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?/i, '');

export const uploadFile = async (file, folder = 'common') => {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('folder', folder);
  return http.upload('/files/upload', formData);
};

export const sha256Hex = async (file) => {
  if (!window.crypto?.subtle) {
    throw new Error('当前浏览器不支持 Web Crypto，无法计算文件摘要');
  }
  const buffer = await file.arrayBuffer();
  const digest = await window.crypto.subtle.digest('SHA-256', buffer);
  return Array.from(new Uint8Array(digest), (byte) =>
    byte.toString(16).padStart(2, '0')).join('');
};

/** 某门课的评价汇总、我的评价和最近几条 */
export const fetchCourseEvaluations = (courseId) => http.get(`/courses/${courseId}/evaluations`);

/** 提交评价，一课一条，重复提交算修改 */
export const submitCourseEvaluation = (courseId, payload) =>
  http.post(`/courses/${courseId}/evaluations`, payload);

/** 管理端评价分页 */
export const fetchAdminEvaluations = (params = {}) =>
  fetchAdminList('/admin/evaluations', params, adaptAdminEvaluation);

/** 管理端评价统计 */
export const fetchAdminEvaluationOverview = () => http.get('/admin/evaluations/overview');

/** 管理端删评价 */
export const deleteAdminEvaluation = (id) => http.delete(`/admin/evaluations/${id}`);

/** 学员删自己的评价 */
export const deleteCourseEvaluation = (courseId) => http.delete(`/courses/${courseId}/evaluations`);

export const presignUploadFile = async (file, folder = 'common', courseCode = null, episode = null) => {
  const sha256 = await sha256Hex(file);
  const result = await http.post('/files/presign-upload', {
    fileName: file.name,
    contentType: file.type || 'application/octet-stream',
    folder,
    sha256,
    size: file.size,
    courseCode,
    episode,
  });
  if (result.deduplicated) return result;

  const response = await fetch(result.uploadUrl, {
    method: 'PUT',
    headers: { 'Content-Type': result.contentType || file.type || 'application/octet-stream' },
    body: file,
  });
  if (!response.ok) {
    throw new ApiError('文件直传失败，请稍后重试', -1, response.status, null);
  }
  return result;
};
