<template>
  <div class="admin-bank admin-fit-page">

    <div class="page-head">
      <div>
        <h1 class="page-title">题库管理</h1>
        <p class="page-sub">统一维护题库 · 组卷时从题库复制题目入库，改完题库可同步到未发布卷面</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn--secondary" @click="openImportModal">
          <Upload class="btn-icon" /> 批量导入
        </button>
        <button class="btn btn--primary" @click="openAdd">
          <Plus class="btn-icon" /> 新增题目
        </button>
      </div>
    </div>

    <div class="stat-strip">
      <div class="stat-item">
        <span class="stat-value">{{ stats.total }}</span>
        <span class="stat-label">总题数</span>
      </div>
      <div class="stat-item">
        <span class="stat-value stat-value--blue">{{ typeCount('single') }}</span>
        <span class="stat-label">单选题</span>
      </div>
      <div class="stat-item">
        <span class="stat-value stat-value--purple">{{ typeCount('multiple') }}</span>
        <span class="stat-label">多选题</span>
      </div>
      <div class="stat-item">
        <span class="stat-value stat-value--gold">{{ typeCount('judgment') }}</span>
        <span class="stat-label">判断题</span>
      </div>
      <div class="stat-item">
        <span class="stat-value stat-value--green">{{ typeCount('application') }}</span>
        <span class="stat-label">问答题</span>
      </div>
    </div>

    <div class="toolbar">
      <select v-model="examFilter" class="select">
        <option value="">全部题目</option>
        <option :value="PUBLIC_SCOPE">公共题库</option>
        <option v-for="exam in exams" :key="exam.id" :value="String(exam.id)">{{ exam.title }}</option>
      </select>
      <select v-model="typeFilter" class="select">
        <option value="">全部题型</option>
        <option v-for="t in qTypeOptions" :key="t.id" :value="t.id">{{ t.label }}</option>
      </select>
      <div class="search-box">
        <span class="search-icon"></span>
        <input v-model.trim="keyword" type="text" class="search-input" placeholder="搜索题干关键词..." />
        <button
          v-if="keyword"
          type="button"
          class="search-clear"
          aria-label="清除搜索内容"
          title="清除搜索内容"
          @click="keyword = ''"
        >
          <Close />
        </button>
      </div>
      <span class="toolbar-result">{{ totalQuestions }} 道题</span>
    </div>

    <div class="question-list">
      <article
        v-for="(q, idx) in pagedQuestions"
        :key="q.id"
        class="question-item"
        :class="{ 'question-item--locked': isQuestionLocked(q) }"
        @click="openEdit(q)"
      >
        <div class="q-index">{{ (page - 1) * PAGE_SIZE + idx + 1 }}</div>
        <div class="q-main">
          <div class="q-top">
            <span class="q-type-chip" :class="`q-type-chip--${q.type}`">{{ q.typeLabel }}</span>
            <span class="q-score">{{ q.score }} 分</span>
            <span class="q-exam">{{ examTitle(q.examId) }}</span>
            <span v-if="!q.examId && Number(q.referenceCount || 0) > 0" class="q-ref">
              被 {{ q.referenceCount }} 张卷引用
            </span>
            <span v-if="isQuestionLocked(q)" class="q-exam" title="该考试已发布或已有作答，题目已锁定；需先下架/删除考试，题目会自动退回公共题库">已发布 · 锁定</span>
            <span v-if="q.answer" class="q-answer mono">答案:{{ q.answer }}</span>
          </div>
          <p class="q-title">{{ q.title }}</p>
        </div>
        <div class="q-actions" @click.stop>
          <button
            v-if="canSyncReferences(q)"
            class="icon-btn"
            title="把本题改动同步到引用它的未发布卷面"
            @click="syncQ(q)"
          ><Refresh /></button>
          <button
            class="icon-btn"
            :title="isQuestionLocked(q) ? '该考试已发布或已有作答，题目已锁定' : '编辑'"
            :disabled="isQuestionLocked(q)"
            @click="openEdit(q)"
          ><EditPen /></button>
          <button
            class="icon-btn icon-btn--danger"
            :title="isQuestionLocked(q) ? '该考试已发布或已有作答，删除已锁定' : '删除'"
            :disabled="isQuestionLocked(q)"
            @click="removeQ(q)"
          ><Delete /></button>
        </div>
      </article>
      <p v-if="pageError" class="empty-tip empty-tip--error">{{ pageError }}</p>
      <p v-else-if="!filteredQuestions.length" class="empty-tip">没有匹配的题目,点击右上角「新增题目」添加。</p>
    </div>

    <AdminPager
      v-model:page="page"
      :total="totalQuestions"
      :total-pages="totalPages"
      :jumpable="totalPages > 5"
    />

    <div v-if="modalOpen" class="modal-backdrop" @click.self="closeModal">
      <div class="modal">
        <div class="modal-head">
          <h2 class="modal-title">{{ readonlyView ? '查看题目' : (editingId ? '编辑题目' : '新增题目') }}</h2>
          <button type="button" class="modal-close" @click="closeModal"><Close /></button>
        </div>
        <p v-if="readonlyView" class="modal-note">
          该考试已发布或已有作答，试卷题目已锁定：此处仅可查看题干、选项、答案与解析。
        </p>
        <form class="modal-body" :class="{ 'modal-body--readonly': readonlyView }" @submit.prevent="saveQ">
          <label class="field">
            <span class="field-label">题型</span>
            <select v-model="form.type" class="field-input" @change="switchType">
              <option v-for="t in qTypeOptions" :key="t.id" :value="t.id">{{ t.label }}</option>
            </select>
          </label>
          <label class="field">
            <span class="field-label">分值</span>
            <input v-model.number="form.score" type="number" min="1" class="field-input" />
            <span class="field-hint">单选 2 · 多选 4 · 判断 2 · 应用题 8</span>
          </label>
          <label class="field">
            <span class="field-label">题干</span>
            <textarea v-model.trim="form.title" rows="3" class="field-input field-textarea" placeholder="请输入题目内容"></textarea>
          </label>
          <template v-if="needOptions">
            <div v-for="opt in form.options" :key="opt.key" class="field">
              <span class="field-label">选项 {{ opt.key }}</span>
              <input
                v-model.trim="opt.text"
                type="text"
                class="field-input"
                :disabled="form.type === 'judgment'"
                :placeholder="`选项 ${opt.key} 内容`"
              />
            </div>
            <label class="field">
              <span class="field-label">答案</span>
              <input
                v-if="form.type === 'multiple'"
                v-model.trim="form.answer"
                type="text"
                class="field-input mono"
                placeholder="多选题答案,如 ABD"
              />
              <select v-else v-model="form.answer" class="field-input">
                <option value="" disabled>请选择正确答案</option>
                <option v-for="opt in form.options" :key="opt.key" :value="opt.key">{{ opt.key }} · {{ opt.text }}</option>
              </select>
            </label>
          </template>
          <template v-else>
            <label class="field">
              <span class="field-label">参考答案</span>
              <textarea
                v-model.trim="form.referenceAnswer"
                rows="4"
                class="field-input field-textarea"
                placeholder="请填写应用题参考答案，作为人工阅卷依据"
              ></textarea>
              <span class="field-hint">人工阅卷时展示给评分管理员，学员答题明细不展示</span>
            </label>
            <label class="field">
              <span class="field-label">解析</span>
              <textarea
                v-model.trim="form.analysis"
                rows="3"
                class="field-input field-textarea"
                placeholder="请填写答题要点与解析（可选）"
              ></textarea>
            </label>
          </template>
          <p v-if="formError" class="form-error">{{ formError }}</p>
          <div class="modal-actions">
            <button type="button" class="btn btn--ghost" @click="closeModal">{{ readonlyView ? '关闭' : '取消' }}</button>
            <button v-if="!readonlyView" type="submit" class="btn btn--primary" :disabled="saving">{{ saving ? '保存中…' : (editingId ? '保存修改' : '添加题目') }}</button>
          </div>
        </form>
      </div>
    </div>

    <div v-if="importModalOpen" class="modal-backdrop" @click.self="closeImportModal">
      <div class="modal modal--import">
        <div class="modal-head">
          <h2 class="modal-title">批量导入题目</h2>
          <button type="button" class="modal-close" @click="closeImportModal"><Close /></button>
        </div>
        <div class="modal-body import-body">
          <p class="import-scope-hint">
            导入后统一进入题库，组卷时在「考试管理」中勾选入卷；同一道题可被多场考试复用。
          </p>

          <div class="field">
            <div class="field-label-row">
              <span class="field-label">题目内容 (JSON 或文本格式)</span>
              <div class="field-helper-btns">
                <button type="button" class="link-btn" @click="fillSampleJSON">填入示例 JSON</button>
                <button type="button" class="link-btn" @click="fillSampleText">填入示例纯文本</button>
              </div>
            </div>
            <textarea
              v-model="importRawText"
              rows="7"
              class="field-input field-textarea mono-input"
              placeholder="在此粘贴题目 JSON 数组，或按格式编写的题目文本..."
              @input="parseQuestions"
            ></textarea>
          </div>

          <div class="file-drop-area" @click="triggerImportFile">
            <input
              ref="importFileInputRef"
              type="file"
              accept=".json,.txt"
              style="display: none"
              @change="handleImportFile"
            />
            <Upload class="file-drop-icon" />
            <span class="file-drop-text">点击上传本地 .json 或 .txt 题库文件进行快速解析</span>
          </div>

          <div v-if="parsedList.length" class="parsed-preview">
            <div class="parsed-status-badge">
              ✓ 已成功解析 {{ parsedList.length }} 道题目
            </div>
            <div class="parsed-list">
              <div v-for="(item, idx) in parsedList.slice(0, 3)" :key="idx" class="parsed-item">
                <span class="parsed-item-type">{{ item.typeLabel }}</span>
                <span class="parsed-item-title">{{ item.title }}</span>
                <span class="parsed-item-score">{{ item.score }}分</span>
              </div>
              <div v-if="parsedList.length > 3" class="parsed-more">
                ... 还有 {{ parsedList.length - 3 }} 道题目
              </div>
            </div>
          </div>
          <p v-else-if="importRawText.trim()" class="form-error">
            未检测到合规题目数据，请检查格式或点击上方「填入示例」参考。
          </p>

          <div class="modal-actions">
            <button type="button" class="btn btn--ghost" @click="closeImportModal">取消</button>
            <button
              type="button"
              class="btn btn--primary"
              :disabled="!parsedList.length || importing"
              @click="confirmImport"
            >
              {{ importing ? '导入中…' : `确认导入 (${parsedList.length} 题)` }}
            </button>
          </div>
        </div>
      </div>
    </div>

    <ConfirmDialog
      v-if="confirmState"
      :title="confirmState.title"
      :subtitle="confirmState.subtitle"
      :rows="confirmState.rows"
      :tip="confirmState.tip"
      :tone="confirmState.tone"
      :confirm-text="confirmState.confirmText"
      @cancel="cancelConfirm"
      @confirm="acceptConfirm"
    />

  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { Plus, EditPen, Delete, Close, Upload, Refresh } from '@element-plus/icons-vue';
import { adminStore, loadExams, loadQuestions } from '../../adminStore.js';
import {
  createAdminQuestion,
  deleteAdminQuestion,
  fetchAdminQuestion,
  fetchAdminQuestionReferences,
  fetchAdminQuestionStats,
  fetchAdminQuestionsPage,
  syncAdminQuestion,
  updateAdminQuestion
} from '../../api/index.js';
import { usePager } from '../../composables/usePager.js';
import { useConfirm } from '../../composables/useConfirm.js';
import { useToast } from '../../composables/useToast.js';
import AdminPager from '../../components/AdminPager.vue';
import ConfirmDialog from '../../components/ConfirmDialog.vue';

const { show: showToast } = useToast();

const { confirmState, askConfirm, cancelConfirm, acceptConfirm } = useConfirm();
const exams = adminStore.exams;

const typeFilter = ref('');
// 题库范围：空=全部题目（公共题 + 各试卷题）；__public__=公共题库；其余=某张试卷
const PUBLIC_SCOPE = '__public__';
const examFilter = ref('');
// 前端题型 id → 后端 type 数字（1单选 2多选 3判断 4问答）
const TYPE_CODE = { single: 1, multiple: 2, judgment: 3, application: 4 };
const keyword = ref('');
const qTypeOptions = [
  { id: 'single',      label: '单选题' },
  { id: 'multiple',    label: '多选题' },
  { id: 'judgment',    label: '判断题' },
  { id: 'application', label: '问答题' }
];

const stats = ref({ total: 0, single: 0, multiple: 0, judgment: 0, application: 0 });
const typeCount = (type) => Number(stats.value[type] || 0);
const isQuestionLocked = (question) => {
  if (!question.examId) return false;
  const exam = exams.find((item) => item.id === question.examId);
  return Boolean(exam && (exam.statusCode !== 1 || Number(exam.attemptCount || 0) > 0));
};
const examTitle = (examId) => {
  if (!examId) return '公共题库';
  const exam = exams.find(e => e.id === examId);
  return exam ? `所属:${exam.title.slice(0, 14)}${exam.title.length > 14 ? '…' : ''}` : '未关联考试';
};

// 只有公共题库里的题，且确实被某张卷引用过，才有「同步」入口
const canSyncReferences = (question) =>
  !question.examId && Number(question.referenceCount || 0) > 0;

const syncQ = async (q) => {
  const id = q.numericId ?? q.id;
  let refs = [];
  try {
    refs = await fetchAdminQuestionReferences(id);
  } catch (err) {
    showToast(err?.message || '读取引用信息失败', 'error');
    return;
  }
  if (!refs.length) {
    showToast('这道题目前没有被任何卷面引用。', 'info');
    return;
  }
  const syncable = refs.filter(r => r.syncable);
  const locked = refs.filter(r => !r.syncable);
  askConfirm({
    tone: 'primary',
    title: '把本题改动同步到卷面？',
    subtitle: `${q.typeLabel} · ${q.score} 分`,
    rows: [
      { label: '可同步卷面', value: syncable.length ? syncable.map(r => r.examTitle).join('、') : '无（引用的卷面都已发布）' },
      { label: '将跳过', value: locked.length ? locked.map(r => `${r.examTitle}（${r.examStatusLabel}）`).join('、') : '无' },
      { label: '同步内容', value: '题干、选项、答案、解析；分值与题号保持不变' }
    ],
    tip: '已发布或已有作答的卷面保持原样，避免改动正在进行的考试。',
    confirmText: '确认同步',
    action: async () => {
      try {
        const result = await syncAdminQuestion(id);
        const updated = Number(result?.updated || 0);
        const skipped = result?.skipped?.length || 0;
        await Promise.all([loadQuestions(), reloadPage()]);
        if (updated) {
          showToast(skipped ? `已同步 ${updated} 张卷面，跳过 ${skipped} 张（已发布/有作答）` : `已同步 ${updated} 张卷面`, 'success');
        } else {
          showToast(`没有可同步的卷面：${skipped} 张已发布或有作答`, 'info');
        }
      } catch (err) {
        showToast(err?.message || '同步失败', 'error');
      }
    }
  });
};

const PAGE_SIZE = 5;
const page = ref(1);
const totalQuestions = ref(0);
const pagedQuestions = ref([]);
const loadingPage = ref(false);
const pageError = ref('');
const totalPages = computed(() => Math.max(1, Math.ceil(totalQuestions.value / PAGE_SIZE)));
const filteredQuestions = computed(() => pagedQuestions.value);

const reloadPage = async () => {
  loadingPage.value = true;
  pageError.value = '';
  try {
    const scope = examFilter.value === PUBLIC_SCOPE
      ? { standalone: true }
      : (examFilter.value ? { examId: Number(examFilter.value) } : {});
    const result = await fetchAdminQuestionsPage({
      ...scope,
      type: TYPE_CODE[typeFilter.value] || undefined,
      keyword: keyword.value.trim() || undefined,
      page: page.value,
      size: PAGE_SIZE,
    });
    totalQuestions.value = result.total;
    pagedQuestions.value = result.records;
    stats.value = await fetchAdminQuestionStats(scope).catch(() => stats.value);
  } catch (error) {
    pagedQuestions.value = [];
    totalQuestions.value = 0;
    // 静默清空会表现成"题库是空的"，必须让管理员知道是加载失败。
    pageError.value = error?.message || '题库加载失败，请重试';
    showToast(pageError.value, 'error');
  } finally {
    loadingPage.value = false;
  }
};

const resetPage = () => {
  // 换筛选条件时回到第 1 页；页码真的变了就交给 page 的 watch 去刷新，
  // 否则（原本就在第 1 页）自己刷——两条路径只发一次请求。
  if (page.value === 1) {
    reloadPage();
  } else {
    page.value = 1;
  }
};
watch([typeFilter, keyword, examFilter], resetPage);
watch(page, () => reloadPage());

onMounted(() => Promise.all([loadExams(), reloadPage()]));

const modalOpen = ref(false);
const editingId = ref(null);
const formError = ref('');
const saving = ref(false);
const readonlyView = ref(false);

const defaultScoreFor = (type) => {
  if (type === 'multiple') return 4;
  if (type === 'application') return 8;
  return 2;
};

const emptyForm = () => ({
  examId: '',
  type: 'single',
  score: defaultScoreFor('single'),
  title: '',
  options: [
    { key: 'A', text: '' }, { key: 'B', text: '' },
    { key: 'C', text: '' }, { key: 'D', text: '' }
  ],
  answer: '',
  referenceAnswer: '',
  analysis: ''
});
const form = ref(emptyForm());

const needOptions = computed(() => form.value.type !== 'application');

const openAdd = () => {
  editingId.value = null;
  formError.value = '';
  // 看过锁定题后必须复位，否则"新增题目"会继承只读状态、填不了任何内容
  readonlyView.value = false;
  form.value = emptyForm();
  modalOpen.value = true;
};

const fillForm = (q) => {
  form.value = {
    examId: q.examId,
    type: q.type,
    score: q.score,
    title: q.title,
    options: (q.options && q.options.length)
      ? q.options.map(o => ({ ...o, text: o.text || o.content || '' }))
      : emptyForm().options,
    answer: q.answer || '',
    referenceAnswer: q.referenceAnswer || '',
    analysis: q.analysis || ''
  };
};

const openEdit = (q) => {
  editingId.value = q.numericId ?? q.id;
  // 已发布/已有作答的题目只读查看
  readonlyView.value = isQuestionLocked(q);
  formError.value = '';
  fillForm(q);
  modalOpen.value = true;
  // 列表行可能是缓存数据，弹窗打开后再取一次最新详情（选项/答案以服务端为准）
  const id = editingId.value;
  if (id != null) {
    fetchAdminQuestion(id)
      .then((detail) => {
        const data = detail?.data ?? detail;
        if (!data || editingId.value !== id || formError.value || readonlyView.value) return;
        fillForm(data);
      })
      .catch(() => { /* 详情失败时沿用列表数据 */ });
  }
};

const closeModal = () => {
  modalOpen.value = false;
  formError.value = '';
  readonlyView.value = false;
};

const switchType = () => {
  const type = form.value.type;
  if (type === 'judgment') {
    form.value.options = [{ key: 'A', text: '正确' }, { key: 'B', text: '错误' }];
  } else if (type === 'application') {
    form.value.answer = '';
  } else {

    const fromJudgment = form.value.options.length === 2
      && form.value.options[0]?.text === '正确'
      && form.value.options[1]?.text === '错误';
    const existing = new Map(form.value.options.map(o => [o.key, o.text || '']));
    form.value.options = ['A', 'B', 'C', 'D'].map(key => ({
      key,
      text: fromJudgment ? '' : (existing.get(key) || '')
    }));
  }

  const keys = form.value.options.map(o => o.key);
  const picked = String(form.value.answer || '').toUpperCase().split('').filter(Boolean);
  if (picked.some(k => !keys.includes(k))) form.value.answer = '';

  form.value.score = defaultScoreFor(type);
};

const typeLabelMap = { single: '单选题', multiple: '多选题', judgment: '判断题', application: '问答题' };

const typeCodeMap = { single: 1, multiple: 2, judgment: 3, application: 4 };

const toSavePayload = (source) => {
  const objective = source.type !== 'application';
  const payload = {
    examId: source.examId ? Number(source.examId) : 0,
    type: typeCodeMap[source.type] ?? 1,
    score: Number(source.score) || defaultScoreFor(source.type),
    title: source.title.trim(),
    correctAnswer: objective ? String(source.answer || '').trim().toUpperCase() : '',
    options: objective
      ? source.options
          .filter(opt => (opt.text || '').trim())
          .map((opt, i) => ({ key: opt.key, content: opt.text.trim(), sortNo: i + 1 }))
      : [],
    analysis: String(source.analysis || '').trim()
  };

  if (!objective) {
    payload.referenceAnswer = String(source.referenceAnswer || '').trim();
  }
  return payload;
};

const saveQ = async () => {
  if (!form.value.title.trim()) { formError.value = '请输入题干。'; return; }
  if (needOptions.value) {
    const hasOption = form.value.options.some(o => o.text.trim());
    if (!hasOption) { formError.value = '请填写选项内容。'; return; }
    if (!form.value.answer.trim()) {
      formError.value = form.value.type === 'multiple' ? '请填写答案(如 ABD)。' : '请选择答案。';
      return;
    }
    if (form.value.type === 'multiple') {
      const keys = form.value.options.map(o => o.key);
      const picked = [...new Set(String(form.value.answer).toUpperCase().split(''))].filter(Boolean);
      if (picked.some(k => !keys.includes(k))) {
        formError.value = `多选题答案只能包含 ${keys.join('/')}。`;
        return;
      }
    }
  }

  saving.value = true;
  try {
    const payload = toSavePayload(form.value);
    if (editingId.value) {
      await updateAdminQuestion(editingId.value, payload);
    } else {
      await createAdminQuestion(payload);
    }
    await loadQuestions();
    await Promise.all([reloadPage(), loadExams()]);
    closeModal();
  } catch (err) {
    formError.value = err?.message || '保存题目失败，请重试。';
  } finally {
    saving.value = false;
  }
};

const removeQ = (q) => {
  if (isQuestionLocked(q)) {
    showToast('该考试已发布或已有作答记录，题目已锁定。', 'info');
    return;
  }
  const exam = adminStore.exams.find(e => e.id === q.examId);
  askConfirm({
    tone: 'danger',
    title: '删除该题目？',
    subtitle: `${q.typeLabel} · ${q.score} 分`,
    rows: [
      { label: '所属考试', value: exam ? exam.title : q.examId },
      { label: '正确答案', value: q.answer }
    ],
    tip: '删除后该题目及其选项将从题库和相关考试中移除，此操作不可恢复。',
    confirmText: '确认删除',
    action: async () => {
      try {
        await deleteAdminQuestion(q.numericId ?? q.id);
        await loadQuestions();
        await reloadPage();
        showToast('题目已删除', 'success');
      } catch (err) {
        showToast(err?.message || '删除题目失败', 'error');
      }
    }
  });
};

const importModalOpen = ref(false);
const importRawText = ref('');
const importFileInputRef = ref(null);
const parsedList = ref([]);
const importing = ref(false);

const openImportModal = () => {
  importRawText.value = '';
  parsedList.value = [];
  importModalOpen.value = true;
};

const closeImportModal = () => {
  importModalOpen.value = false;
  importRawText.value = '';
  parsedList.value = [];
};

const fillSampleJSON = () => {
  const sample = [
    {
      type: 'single',
      typeLabel: '单选题',
      title: '在企业级微服务架构中，服务注册中心的核心功能是什么？',
      score: 2,
      options: [
        { key: 'A', text: '服务地址的管理、健康检查与动态发现' },
        { key: 'B', text: '分布式数据库事务持久化管理' },
        { key: 'C', text: '前端页面静态资源的 CDN 加速' },
        { key: 'D', text: '统一生成前端客户端调用代码' }
      ],
      answer: 'A'
    },
    {
      type: 'multiple',
      typeLabel: '多选题',
      title: '在高并发系统中，常见的流量削峰与防雪崩手段包含以下哪些？',
      score: 4,
      options: [
        { key: 'A', text: '分布式消息队列异步化处理' },
        { key: 'B', text: '令牌桶/漏桶算法限流' },
        { key: 'C', text: '服务熔断与降级保护' },
        { key: 'D', text: '完全关闭所有日志输出' }
      ],
      answer: 'ABC'
    },
    {
      type: 'judgment',
      typeLabel: '判断题',
      title: 'Vue 3 的 Composition API 可以有效提升复杂大型组件的逻辑复用与代码可维护性。',
      score: 2,
      options: [
        { key: 'A', text: '正确' },
        { key: 'B', text: '错误' }
      ],
      answer: 'A'
    },
    {
      type: 'application',
      typeLabel: '问答题',
      title: '请简述分布式系统中消息队列可能带来的一致性问题及应对措施。',
      score: 8,
      referenceAnswer: '覆盖消息丢失、重复消费、顺序性与消息积压；对应措施为生产端确认、消费端幂等、分区键保序与积压监控扩容。',
      analysis: '按问题识别、应对措施、监控告警三个层次给分。'
    }
  ];
  importRawText.value = JSON.stringify(sample, null, 2);
  parseQuestions();
};

const fillSampleText = () => {
  importRawText.value = `1. [单选题] Spring Boot 3 最低要求的 JDK 版本是？ (2分)
A. JDK 8
B. JDK 11
C. JDK 17
D. JDK 21
答案: C

2. [判断题] Redis 默认是单线程模型处理网络请求和命令执行。 (2分)
A. 正确
B. 错误
答案: A

3. [问答题] 简述接口幂等性的常见实现思路。 (8分)
参考答案: 使用唯一请求号配合去重表或分布式锁，保证同一请求只处理一次。
解析: 按幂等键设计、去重存储、重试策略三个层次给分。`;
  parseQuestions();
};

const parseQuestions = () => {
  const raw = importRawText.value.trim();
  if (!raw) {
    parsedList.value = [];
    return;
  }

  if (raw.startsWith('[') || raw.startsWith('{')) {
    try {
      const parsed = JSON.parse(raw);
      const arr = Array.isArray(parsed) ? parsed : [parsed];
      parsedList.value = arr.map(item => ({
        type: item.type || 'single',
        typeLabel: typeLabelMap[item.type || 'single'] || '单选题',
        title: item.title || '',
        score: Number(item.score) || defaultScoreFor(item.type || 'single'),
        options: item.options || [
          { key: 'A', text: '选项 A' },
          { key: 'B', text: '选项 B' }
        ],
        answer: (item.type || 'single') === 'application' ? '' : String(item.answer || '').toUpperCase(),
        referenceAnswer: item.referenceAnswer || '',
        analysis: item.analysis || ''
      })).filter(q => q.title.trim());
      return;
    } catch (e) {

    }
  }

  const items = [];
  const blocks = raw.split(/\n\s*\n+/);
  for (const block of blocks) {
    const lines = block.split('\n').map(l => l.trim()).filter(Boolean);
    if (!lines.length) continue;
    let titleLine = lines[0].replace(/^\d+[\.、\s]*/, '');
    let type = 'single';
    let score = 0;
    if (titleLine.includes('多选')) type = 'multiple';
    else if (titleLine.includes('判断')) type = 'judgment';
    else if (titleLine.includes('问答')) type = 'application';

    titleLine = titleLine.replace(/\[(单选题?|多选题?|判断题?|问答题?)\]\s*/g, '');
    const scoreMatch = titleLine.match(/[\(（](\d+)分[\)）]/);
    if (scoreMatch) {
      score = parseInt(scoreMatch[1], 10);
      titleLine = titleLine.replace(/[\(（]\d+分[\)）]/, '').trim();
    }

    if (!score) score = defaultScoreFor(type);

    const options = [];
    let answer = '';
    let referenceAnswer = '';
    let analysis = '';
    for (let i = 1; i < lines.length; i++) {
      const line = lines[i];
      if (/^答案[:：\s]*/i.test(line)) {
        answer = line.replace(/^答案[:：\s]*/i, '').trim().toUpperCase();
      } else if (/^参考答案[:：\s]*/i.test(line)) {
        referenceAnswer = line.replace(/^参考答案[:：\s]*/i, '').trim();
      } else if (/^(解析|答案解析)[:：\s]*/i.test(line)) {
        analysis = line.replace(/^(解析|答案解析)[:：\s]*/i, '').trim();
      } else {
        const optMatch = line.match(/^([A-D])[\.、\s]+(.*)$/);
        if (optMatch) {
          options.push({ key: optMatch[1].toUpperCase(), text: optMatch[2].trim() });
        }
      }
    }

    if (type === 'judgment' && !options.length) {
      options.push({ key: 'A', text: '正确' }, { key: 'B', text: '错误' });
    }

    if (titleLine) {
      items.push({
        type,
        typeLabel: typeLabelMap[type] || '单选题',
        title: titleLine,
        score,
        options: options.length ? options : [
          { key: 'A', text: '选项 A' },
          { key: 'B', text: '选项 B' }
        ],
        answer: type === 'application' ? '' : (answer || 'A'),
        referenceAnswer,
        analysis
      });
    }
  }
  parsedList.value = items;
};

const triggerImportFile = () => {
  importFileInputRef.value?.click();
};

const handleImportFile = (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = (loadEvent) => {
    importRawText.value = String(loadEvent.target.result || '');
    parseQuestions();
    showToast(`文件【${file.name}】已载入，成功解析 ${parsedList.value.length} 道题目`, 'success');
  };
  reader.readAsText(file);
};

const confirmImport = async () => {
  if (!parsedList.value.length) {
    showToast('没有可导入的有效题目', 'error');
    return;
  }

  importing.value = true;
  const failures = [];
  for (const item of parsedList.value) {
    try {
      await createAdminQuestion(toSavePayload({ ...item, examId: '' }));
    } catch (error) {
      failures.push(error?.message || '未知错误');
    }
  }
  await loadQuestions();
  importing.value = false;
  await reloadPage();

  const done = parsedList.value.length - failures.length;
  if (failures.length) {
    showToast(`导入完成：成功 ${done} 题，失败 ${failures.length} 题。${failures[0]}`, 'error');
  } else {
    showToast(`已成功导入 ${done} 道新题目到统一题库，可在考试管理组卷时选取！`, 'success');
    closeImportModal();
  }
};
</script>

<style scoped>

* { margin: 0; padding: 0; box-sizing: border-box; }
button, input, select, textarea { font-family: inherit; }
button { cursor: pointer; }

.admin-bank {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 100%;
}

.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.page-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--app-heading);
  letter-spacing: -0.02em;
}

.page-sub {
  margin-top: 4px;
  font-size: 13px;
  color: var(--app-text-4);
}

.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  font-size: 13px;
  font-weight: 600;
  border-radius: 10px;
  border: 1px solid transparent;
  transition: background 0.15s, border-color 0.15s, transform 0.15s;
}
.btn:active { transform: translateY(1px); }
.btn-icon { width: 15px; height: 15px; }

.btn--primary {
  background: linear-gradient(135deg, var(--app-brand), var(--app-brand-deep));
  color: var(--app-brand-on);
  border-color: var(--app-brand-deep);
  box-shadow: 0 2px 6px var(--app-brand-glow);
}
.btn--primary:hover { background: linear-gradient(135deg, var(--app-brand-hi), var(--app-brand-deep)); }

.page-head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.btn--secondary {
  background: var(--app-blue-bg);
  color: var(--app-blue-fg);
  border-color: var(--app-blue-line);
}
.btn--secondary:hover {
  background: var(--app-blue-bg);
  color: var(--app-blue-fg);
  border-color: var(--app-blue-line);
}

.btn--ghost {
  background: var(--app-surface);
  color: var(--app-text-2);
  border-color: var(--app-text-6);
}
.btn--ghost:hover { border-color: var(--app-brand); color: var(--app-brand-ink); }

.stat-strip {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 14px;
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 12px;
}

.stat-value {
  font-size: 22px;
  font-weight: 800;
  color: var(--app-heading);
  font-variant-numeric: tabular-nums;
}
.stat-value--blue   { color: var(--app-accent-deep); }
.stat-value--purple { color: var(--app-violet-fg); }
.stat-value--gold   { color: var(--app-amber-fg); }
.stat-value--green  { color: var(--app-emerald-fg); }

.stat-label {
  font-size: 12px;
  color: var(--app-text-4);
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 12px;
  flex-wrap: wrap;
}

.select {
  padding: 9px 12px;
  font-size: 13px;
  color: var(--app-text-2);
  background: var(--app-surface-2);
  border: 1px solid var(--app-border);
  border-radius: 10px;
  outline: none;
  max-width: 260px;
  transition: border-color 0.15s;
}
.select:focus { border-color: var(--app-accent-strong); }

.search-box {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  min-width: 180px;
  padding: 0 12px;
  background: var(--app-surface-2);
  border: 1px solid var(--app-border);
  border-radius: 10px;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.search-box:focus-within {
  border-color: var(--app-accent-strong);
  box-shadow: 0 0 0 3px var(--app-accent-a12);
}

.search-icon {
  position: relative;
  width: 14px;
  height: 14px;
  flex-shrink: 0;
}
.search-icon::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  width: 9px;
  height: 9px;
  border: 2px solid var(--app-text-4);
  border-radius: 50%;
}
.search-icon::after {
  content: '';
  position: absolute;
  bottom: 0;
  right: 0;
  width: 6px;
  height: 2px;
  background: var(--app-text-4);
  border-radius: 1px;
  transform: rotate(45deg);
  transform-origin: right center;
}

.search-input {
  flex: 1;
  min-width: 0;
  padding: 9px 0;
  font-size: 13px;
  color: var(--app-text);
  background: transparent;
  border: none;
  outline: none;
}

.search-clear {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 24px;
  width: 24px;
  height: 24px;
  padding: 0;
  color: var(--app-text-4);
  background: transparent;
  border: 0;
  border-radius: 50%;
  cursor: pointer;
}
.search-clear:hover { color: var(--app-text-2); background: var(--app-chip); }
.search-clear svg { width: 14px; height: 14px; }

.toolbar-result {
  margin-left: auto;
  font-size: 12px;
  color: var(--app-text-5);
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.question-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px;
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.15s, color 0.15s, box-shadow 0.15s;
}
.question-item:hover {
  background: var(--app-accent-soft);
  box-shadow: inset 3px 0 0 var(--app-accent);
}
.question-item:hover .q-title,
.question-item:hover .q-score,
.question-item:hover .q-exam { color: var(--app-accent-deep); }
.question-item--locked { cursor: default; }

.question-item:hover .q-index,
.question-item:hover .q-type-chip--single { background: var(--app-surface); }

.q-index {
  width: 26px;
  height: 26px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 800;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  border-radius: 8px;
  flex-shrink: 0;
}

.q-main {
  flex: 1;
  min-width: 0;
}

.q-top {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.q-type-chip {
  padding: 2px 8px;
  font-size: 10px;
  font-weight: 700;
  border-radius: 9999px;
}
.q-type-chip--single      { color: var(--app-accent-deep); background: var(--app-accent-soft); }
.q-type-chip--multiple    { color: var(--app-violet-fg); background: var(--app-violet-bg); }
.q-type-chip--judgment    { color: var(--app-amber-fg); background: var(--app-amber-bg); }
.q-type-chip--application { color: var(--app-emerald-fg); background: var(--app-emerald-bg); }

.q-score {
  font-size: 11px;
  font-weight: 600;
  color: var(--app-text-4);
}

.q-exam {
  font-size: 11px;
  color: var(--app-text-5);
}

.q-ref {
  padding: 1px 7px;
  font-size: 10px;
  font-weight: 700;
  color: var(--app-blue-fg);
  background: var(--app-blue-bg);
  border-radius: 9999px;
}

.q-answer {
  font-size: 11px;
  font-weight: 700;
  color: var(--app-emerald-fg);
}

.q-title {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--app-text);
  word-break: break-all;
}

.q-actions {
  display: inline-flex;
  gap: 6px;
  flex-shrink: 0;
}

.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: var(--app-text-3);
  background: var(--app-surface-2);
  border: 1px solid var(--app-border);
  border-radius: 8px;
  transition: background 0.15s, color 0.15s, border-color 0.15s;
}
.icon-btn svg { width: 14px; height: 14px; }
.icon-btn:hover { background: var(--app-accent-soft); color: var(--app-accent-deep); border-color: var(--app-accent-border); }
.icon-btn--danger:hover { background: var(--app-rose-bg); color: var(--app-rose-fg); border-color: var(--app-rose-line); }
.icon-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.icon-btn:disabled:hover {
  color: var(--app-text-3);
  background: var(--app-surface-2);
  border-color: var(--app-border);
}

.empty-tip {
  padding: 40px 0;
  text-align: center;
  font-size: 13px;
  color: var(--app-text-5);
}
.empty-tip--error {
  color: #b23b3b;
}

.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: var(--app-scrim);
  backdrop-filter: blur(2px);
}

.modal {
  width: 100%;
  max-width: 560px;
  max-height: 88vh;
  overflow-y: auto;
  background: var(--app-surface);
  border-radius: 16px;
  box-shadow: 0 24px 48px rgba(15, 30, 51, 0.25);
  animation: modal-in 0.22s ease-out;
}

@keyframes modal-in {
  from { opacity: 0; transform: translateY(10px) scale(0.98); }
  to   { opacity: 1; transform: translateY(0) scale(1); }
}

.modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--app-border-soft);
}

.modal-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--app-heading);
}

.modal-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  color: var(--app-text-4);
  background: transparent;
  border: none;
  border-radius: 8px;
  transition: background 0.15s, color 0.15s;
}
.modal-close svg { width: 16px; height: 16px; }
.modal-close:hover { background: var(--app-surface-3); color: var(--app-heading); }

.modal-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 20px;
}

/* 只读查看：内容保留、可选中复制，但不能编辑 */
.modal-body--readonly input,
.modal-body--readonly textarea,
.modal-body--readonly select {
  pointer-events: none;
  background: var(--app-surface-2);
  color: var(--app-text-2);
}

.modal-note {
  margin: 0 20px;
  padding: 9px 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--app-amber-fg);
  background: var(--app-amber-bg);
  border-radius: 8px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-text-3);
}

.field-hint {
  color: var(--app-text-5);
  font-size: 11px;
  line-height: 1.5;
}

.field-input {
  width: 100%;
  padding: 10px 12px;
  font-size: 13px;
  color: var(--app-text);
  background: var(--app-surface-2);
  border: 1px solid var(--app-border);
  border-radius: 10px;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.field-input:focus {
  border-color: var(--app-accent-strong);
  box-shadow: 0 0 0 3px var(--app-accent-a12);
}

.field-textarea {
  resize: vertical;
  min-height: 64px;
  line-height: 1.6;
}

.mono { font-family: 'JetBrains Mono', ui-monospace, monospace; }

.form-error {
  font-size: 12px;
  color: var(--app-rose-fg);
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 4px;
}

.modal--import {
  max-width: 600px;
}

.import-body {
  gap: 14px;
}

.import-scope-hint {
  margin: 0;
  padding: 10px 12px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--app-text-3, #64748b);
  background: var(--app-surface-2, #f5f7fa);
  border: 1px solid var(--app-border-soft, #eef2f6);
  border-radius: 8px;
}

.field-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.field-helper-btns {
  display: flex;
  align-items: center;
  gap: 8px;
}

.link-btn {
  background: none;
  border: none;
  font-size: 11px;
  font-weight: 600;
  color: var(--app-blue-fg);
  cursor: pointer;
  padding: 0;
  text-decoration: underline;
}
.link-btn:hover {
  color: var(--app-blue-fg);
}

.mono-input {
  font-family: 'JetBrains Mono', ui-monospace, monospace;
  font-size: 12px;
  min-height: 120px;
  white-space: pre;
}

.file-drop-area {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 10px 14px;
  background: var(--app-surface-2);
  border: 1.5px dashed var(--app-border-strong);
  border-radius: 10px;
  cursor: pointer;
  color: var(--app-text-4);
  transition: all 0.15s ease;
}
.file-drop-area:hover {
  background: var(--app-surface-3);
  border-color: #2563EB;
  color: var(--app-blue-fg);
}
.file-drop-icon {
  width: 16px;
  height: 16px;
}
.file-drop-text {
  font-size: 12px;
  font-weight: 500;
}

.parsed-preview {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  background: var(--app-emerald-bg);
  border: 1px solid var(--app-emerald-line);
  border-radius: 10px;
}

.parsed-status-badge {
  font-size: 12px;
  font-weight: 700;
  color: var(--app-emerald-fg);
}

.parsed-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.parsed-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--app-text);
  background: var(--app-surface);
  padding: 6px 10px;
  border-radius: 6px;
  border: 1px solid var(--app-emerald-line);
}

.parsed-item-type {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 4px;
  background: var(--app-blue-bg);
  color: var(--app-violet-fg);
  flex-shrink: 0;
}

.parsed-item-title {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.parsed-item-score {
  font-size: 11px;
  color: var(--app-text-4);
  font-weight: 600;
  flex-shrink: 0;
}

.parsed-more {
  font-size: 11px;
  color: var(--app-emerald-fg);
  font-style: italic;
  padding-left: 4px;
}

@media (max-width: 640px) {
  .stat-strip { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
</style>
