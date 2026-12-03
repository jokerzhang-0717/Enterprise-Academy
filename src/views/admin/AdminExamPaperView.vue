<template>
  <div ref="pageRef" class="paper-page admin-fit-page" :style="pageStyle">

    <div class="paper-head">
      <div class="paper-crumbs">
        <button type="button" class="crumb-link" @click="goBack">
          <ArrowLeft class="crumb-icon" /> 考试管理
        </button>
      </div>
      <div class="paper-head-main">
        <h1 class="page-title">试卷组卷</h1>
        <span v-if="exam" class="page-sub">· {{ exam.title }}</span>
        <span v-if="exam" class="status-pill" :class="`status-pill--${exam.state}`">
          {{ stateLabel }}
        </span>
      </div>
    </div>

    <div v-if="locked && exam" class="lock-banner">
      该考试已发布或已有作答记录，试卷已锁定，此处仅可查看，不再支持调整。
    </div>

    <!-- 内联 flex 覆盖 admin-fit-page 里 `> :not(...) { flex: 0 0 auto }` 的兜底规则 -->
    <div class="paper-layout" style="flex: 1 1 0; min-height: 0">

      <section class="pool-panel">
        <div class="panel-head">
          <div>
            <h2 class="panel-title">题库选题</h2>
            <p class="panel-sub">点击题目加入右侧试卷，也可按当前筛选随机抽取</p>
          </div>
          <span class="pool-count">{{ filteredPool.length }} / {{ questions.length }} 道</span>
        </div>

        <div class="pool-tools">
          <div class="type-tabs" role="tablist" aria-label="按题型筛选">
            <button
              v-for="type in questionTypes"
              :key="type.value"
              type="button"
              class="type-tab"
              :class="{ 'type-tab--active': typeFilter === type.value }"
              @click="typeFilter = type.value"
            >
              {{ type.label }}
            </button>
          </div>
          <label class="search-box">
            <Search class="search-icon" />
            <input
              v-model.trim="keyword"
              type="search"
              class="search-input"
              placeholder="搜索题干关键词…"
              aria-label="搜索题干关键词"
            />
          </label>
          <div class="random-box">
            <input
              v-model.number="randomCount"
              type="number"
              min="1"
              class="random-input"
              aria-label="随机抽题数量"
            />
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              :disabled="locked || remaining <= 0 || !filteredPool.length"
              @click="addRandom"
            >
              <Refresh class="btn-icon" /> 随机加入
            </button>
          </div>
        </div>

        <div ref="poolListRef" class="pool-list" :style="poolListStyle">
          <article
            v-for="question in pagedPool"
            :key="question.numericId"
            class="pool-item"
            :class="{ 'pool-item--added': isAdded(question) }"
            @click="preview = question"
          >
            <div class="pool-item-tags">
              <span class="type-chip" :class="`type-chip--${question.type}`">{{ question.typeLabel }}</span>
              <span class="score-chip">{{ question.score }} 分</span>
            </div>
            <div class="pool-item-body">
              <p class="question-title">{{ question.title }}</p>
              <p v-if="optionPreview(question)" class="option-preview">{{ optionPreview(question) }}</p>
            </div>
            <button
              type="button"
              class="add-btn"
              :class="{ 'add-btn--added': isAdded(question) }"
              :disabled="locked || (!isAdded(question) && question.score > remaining)"
              :title="!isAdded(question) && question.score > remaining ? '剩余分值不足' : ''"
              @click.stop="toggleQuestion(question)"
            >
              <Check v-if="isAdded(question)" class="btn-icon" />
              <Plus v-else class="btn-icon" />
              {{ isAdded(question) ? '已加入' : '加入' }}
            </button>
          </article>
          <p v-if="!filteredPool.length" class="empty-tip">没有匹配的题目，请调整题型或关键词。</p>
        </div>

        <div class="pool-pager">
          <AdminPager
            v-model:page="page"
            :total="filteredPool.length"
            :total-pages="totalPages"
            jumpable
          />
        </div>

      </section>

      <aside class="selected-panel">
        <div class="panel-head selected-head">
          <div>
            <h2 class="panel-title">已选试卷</h2>
            <p class="panel-sub">按加入顺序排列 · 满分 100 分</p>
          </div>
          <button
            v-if="!locked && selectedIds.length"
            type="button"
            class="clear-btn"
            @click="clearAll"
          >清空</button>
        </div>

        <div class="score-card">
          <div class="score-line">
            <span class="score-current">{{ selectedTotal }}</span>
            <span class="score-total">/ 100 分</span>
            <span class="score-remain">剩余 {{ remaining }} 分</span>
          </div>
          <div class="score-track">
            <div
              class="score-fill"
              :class="{ 'score-fill--done': selectedTotal === 100 }"
              :style="{ width: `${Math.min(100, selectedTotal)}%` }"
            ></div>
          </div>
          <p class="score-tip">及格分固定 60 分，试卷满分需恰好 100 分才能保存</p>
        </div>

        <div class="selected-list">
          <div v-for="(question, index) in selectedQuestions" :key="question.numericId" class="selected-item">
            <span class="selected-index">{{ index + 1 }}</span>
            <div class="selected-body">
              <div class="selected-meta">
                <span class="type-chip" :class="`type-chip--${question.type}`">{{ question.typeLabel }}</span>
                <span class="score-chip">{{ question.score }} 分</span>
              </div>
              <p class="selected-title">{{ question.title }}</p>
            </div>
            <button
              type="button"
              class="remove-btn"
              :disabled="locked"
              title="移除该题"
              @click="removeQuestion(question)"
            ><Close class="btn-icon" /></button>
          </div>
          <div v-if="!selectedQuestions.length" class="selected-empty">
            <span class="selected-empty-icon">＋</span>
            <p>还没有选择题目</p>
            <span>从左侧题库点击「加入」开始组卷</span>
          </div>
        </div>

        <div class="selected-footer">
          <p v-if="validationMsg" class="form-error">{{ validationMsg }}</p>
          <button
            type="button"
            class="btn btn--primary btn--block"
            :disabled="locked || saving || selectedTotal !== 100"
            @click="savePaper"
          >
            {{ saving ? '保存中…' : (locked ? '试卷已锁定' : '保存组卷') }}
          </button>
          <button type="button" class="btn btn--ghost btn--block" @click="goBack">返回考试管理</button>
        </div>
      </aside>
    </div>

    <!-- 点题目卡片查看完整题干、选项、答案与解析 -->
    <div v-if="preview" class="modal-backdrop" @click.self="preview = null">
      <div class="modal">
        <div class="modal-head">
          <h2 class="modal-title">题目详情</h2>
          <button type="button" class="modal-close" @click="preview = null"><Close /></button>
        </div>
        <div class="modal-body">
          <div class="preview-meta">
            <span class="type-chip" :class="`type-chip--${preview.type}`">{{ preview.typeLabel }}</span>
            <span class="score-chip">{{ preview.score }} 分</span>
            <span v-if="isAdded(preview)" class="preview-flag">已在本卷</span>
          </div>
          <p class="preview-title">{{ preview.title }}</p>
          <ul v-if="(preview.options || []).length" class="preview-options">
            <li
              v-for="option in preview.options"
              :key="option.key"
              class="preview-option"
              :class="{ 'preview-option--answer': isCorrectOption(preview, option) }"
            >
              <span class="preview-key">{{ option.key }}</span>
              <span class="preview-text">{{ option.text }}</span>
            </li>
          </ul>
          <p v-if="preview.referenceAnswer" class="preview-block">
            <span class="preview-label">参考答案</span>{{ preview.referenceAnswer }}
          </p>
          <p v-if="preview.analysis" class="preview-block">
            <span class="preview-label">解析</span>{{ preview.analysis }}
          </p>
        </div>
        <div class="modal-actions">
          <button type="button" class="btn btn--ghost" @click="preview = null">关闭</button>
          <button
            v-if="!locked"
            type="button"
            class="btn btn--primary"
            :disabled="preview.score > remaining && !isAdded(preview)"
            @click="toggleQuestion(preview)"
          >{{ isAdded(preview) ? '从本卷移除' : '加入本卷' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowLeft, Search, Refresh, Close, Check, Plus } from '@element-plus/icons-vue';
import { adminStore, loadExams, loadQuestions } from '../../adminStore.js';
import { fetchAdminExam, fetchAdminQuestions, updateAdminExam } from '../../api/index.js';
import { usePager } from '../../composables/usePager.js';
import { useToast } from '../../composables/useToast.js';
import AdminPager from '../../components/AdminPager.vue';

const route = useRoute();
const router = useRouter();
const { show: showToast } = useToast();

const examId = computed(() => String(route.params.examId || ''));
const exam = ref(null);
const saving = ref(false);
const selectedIds = ref([]);
const typeFilter = ref('');
const keyword = ref('');
const randomCount = ref(5);
const validationMsg = ref('');

const questions = adminStore.questions; // 选题池：只有公共题库（standalone）
const examQuestions = ref([]);          // 当前试卷已有的题目（卷面副本，带 sourceId）
const questionTypes = [
  { value: '', label: '全部' },
  { value: 'single', label: '单选' },
  { value: 'multiple', label: '多选' },
  { value: 'judgment', label: '判断' },
  { value: 'application', label: '问答' },
];

const stateLabelMap = { 1: '待发布', 2: '待开始', 3: '进行中', 4: '已结束' };
const stateLabel = computed(() => stateLabelMap[exam.value?.statusCode] || '—');

const locked = computed(() =>
  !exam.value || exam.value.statusCode !== 1 || Number(exam.value.attemptCount || 0) > 0,
);

const filteredPool = computed(() => questions.filter((question) => {
  const matchesType = !typeFilter.value || question.type === typeFilter.value;
  const matchesKeyword = !keyword.value || String(question.title || '').includes(keyword.value);
  return matchesType && matchesKeyword;
}));

// 题库分页：每页条数按可视高度算，卡片高度再拉伸到刚好填满剩余空间
const POOL_ITEM_HEIGHT = 60;
const POOL_ITEM_GAP = 6;
const POOL_PAGE_MIN = 3;
const poolPageSize = ref(7);
const poolItemHeight = ref(POOL_ITEM_HEIGHT);
const { page, totalPages, paged: pagedPool, resetPage } = usePager(filteredPool, () => poolPageSize.value);
const poolListRef = ref(null);
const poolListStyle = computed(() => ({ '--pool-item-h': `${poolItemHeight.value}px` }));
const syncPoolPageSize = () => {
  const el = poolListRef.value;
  if (!el) return;
  const style = window.getComputedStyle(el);
  const padding = (Number.parseFloat(style.paddingTop) || 0) + (Number.parseFloat(style.paddingBottom) || 0);
  const available = el.clientHeight - padding;
  if (available <= 0) return;
  const count = Math.max(
    POOL_PAGE_MIN,
    Math.floor((available + POOL_ITEM_GAP) / (POOL_ITEM_HEIGHT + POOL_ITEM_GAP)),
  );
  // 余下的零头摊到每张卡片上，避免底部留一条空白
  const height = Math.max(
    POOL_ITEM_HEIGHT,
    (available - (count - 1) * POOL_ITEM_GAP) / count,
  );
  if (count !== poolPageSize.value) poolPageSize.value = count;
  const rounded = Math.round(height * 100) / 100;
  if (rounded !== poolItemHeight.value) poolItemHeight.value = rounded;
};
watch([typeFilter, keyword], () => {
  resetPage();
  poolListRef.value?.scrollTo({ top: 0 });
});
watch(page, () => {
  poolListRef.value?.scrollTo({ top: 0 });
});

const questionById = computed(() => {
  const map = new Map();
  examQuestions.value.forEach((question) => map.set(question.numericId, question));
  questions.forEach((question) => {
    if (!map.has(question.numericId)) map.set(question.numericId, question);
  });
  return map;
});
// 卷面副本靠 sourceId 指回题库题；题库题自身 sourceId 为空
const sourceKeyOf = (question) => Number(question?.sourceId || question?.numericId || 0);
const selectedQuestions = computed(() =>
  selectedIds.value.map((id) => questionById.value.get(id)).filter(Boolean),
);
const selectedSourceKeys = computed(
  () => new Set(selectedQuestions.value.map(sourceKeyOf)),
);
const selectedTotal = computed(() => Number(
  selectedQuestions.value.reduce((sum, question) => sum + Number(question.score || 0), 0).toFixed(2),
));
const remaining = computed(() => Number((100 - selectedTotal.value).toFixed(2)));

const isAdded = (question) => selectedSourceKeys.value.has(sourceKeyOf(question));

// 题目详情预览
const preview = ref(null);
const isCorrectOption = (question, option) => {
  const answer = String(question.answer || '').toUpperCase();
  return Boolean(answer) && answer.includes(String(option.key || '').toUpperCase());
};
const optionPreview = (question) =>
  (question.options || []).slice(0, 4).map((option) => `${option.key}. ${option.text}`).join('   ');

const load = async () => {
  if (!examId.value) return;
  validationMsg.value = '';
  try {
    const [, , detail, ownQuestions] = await Promise.all([
      loadExams(),
      loadQuestions(),
      fetchAdminExam(examId.value),
      fetchAdminQuestions(examId.value),
    ]);
    exam.value = detail;
    // 双保险：只接受确实属于本卷的题目，避免题库接口漏过滤时整库被当成"已选"
    const current = Number(examId.value);
    const own = (ownQuestions || []).filter(
      (question) => question.examId == null || Number(question.examId) === current,
    );
    examQuestions.value = own;
    selectedIds.value = own.map((question) => question.numericId);
    resetPage();
    // 锁定横幅出现后列表变矮，重新换算每页条数
    nextTick(syncPoolPageSize);
  } catch (error) {
    showToast(error?.message || '加载试卷失败，请稍后重试。', 'error');
  }
};
onMounted(load);
watch(examId, load);

// 整个组卷页锁定在视口内：题目区自己滚动，页面不跟着滚
const pageRef = ref(null);
const pageHeight = ref('');
const pageStyle = computed(() => (pageHeight.value
  ? { height: pageHeight.value, minHeight: '0px', flex: '0 0 auto' }
  : {}));
const syncPageHeight = () => {
  const el = pageRef.value;
  if (!el) return;
  const top = el.getBoundingClientRect().top + window.scrollY;
  pageHeight.value = `${Math.max(460, Math.round(window.innerHeight - top - 16))}px`;
  // 锁高之后才知道题目列表的可用高度，顺势换算每页条数
  nextTick(syncPoolPageSize);
};
// 进场过渡动画期间元素位置还在变，多测几次取最后位置
const heightTimers = [];
let listObserver = null;
onMounted(async () => {
  await nextTick();
  syncPageHeight();
  [80, 180, 300, 460, 700].forEach((delay) => {
    heightTimers.push(setTimeout(syncPageHeight, delay));
  });
  window.addEventListener('resize', syncPageHeight);
  // 列表高度一旦变化（横幅出现、窗口缩放、字体回流）就重算，避免底部留空
  if (poolListRef.value && typeof ResizeObserver === 'function') {
    listObserver = new ResizeObserver(() => syncPoolPageSize());
    listObserver.observe(poolListRef.value);
  }
});
onBeforeUnmount(() => {
  heightTimers.forEach((timer) => clearTimeout(timer));
  window.removeEventListener('resize', syncPageHeight);
  listObserver?.disconnect();
  listObserver = null;
});

const toggleQuestion = (question) => {
  if (locked.value) return;
  if (isAdded(question)) {
    // 移除按来源题匹配，避免题库题与其卷面副本被当成两道题
    const key = sourceKeyOf(question);
    selectedIds.value = selectedQuestions.value
      .filter((item) => sourceKeyOf(item) !== key)
      .map((item) => item.numericId);
    validationMsg.value = '';
    return;
  }
  if (question.score > remaining.value) {
    showToast('剩余分值不足，请先移除部分题目。', 'info');
    return;
  }
  selectedIds.value = [...selectedIds.value, question.numericId];
  validationMsg.value = '';
};

const removeQuestion = (question) => {
  if (locked.value) return;
  const key = sourceKeyOf(question);
  selectedIds.value = selectedQuestions.value
    .filter((item) => sourceKeyOf(item) !== key)
    .map((item) => item.numericId);
  validationMsg.value = '';
};

const clearAll = () => {
  if (locked.value) return;
  selectedIds.value = [];
  validationMsg.value = '';
};

const addRandom = () => {
  if (locked.value) return;
  const already = new Set(selectedIds.value);
  const available = filteredPool.value.filter(
    (question) => !isAdded(question) && !already.has(question.numericId) && question.score <= remaining.value,
  );
  const shuffled = [...available];
  for (let index = shuffled.length - 1; index > 0; index -= 1) {
    const swapIndex = Math.floor(Math.random() * (index + 1));
    [shuffled[index], shuffled[swapIndex]] = [shuffled[swapIndex], shuffled[index]];
  }
  const count = Math.max(0, Math.floor(Number(randomCount.value) || 0));
  let left = remaining.value;
  const picked = [];
  for (const question of shuffled) {
    if (picked.length >= count) break;
    const score = Number(question.score || 0);
    if (score <= left) {
      picked.push(question);
      left = Number((left - score).toFixed(2));
    }
  }
  if (!picked.length) {
    showToast(remaining.value <= 0 ? '试卷已满 100 分。' : '当前筛选下没有符合剩余分值的题目。', 'info');
    return;
  }
  selectedIds.value = [...selectedIds.value, ...picked.map((question) => question.numericId)];
  validationMsg.value = '';
  if (picked.length < count) {
    showToast(`已随机加入 ${picked.length} 题，剩余分值不足以再加入更多题目。`, 'info');
  }
};

const savePaper = async () => {
  if (locked.value || saving.value) return;
  if (selectedTotal.value !== 100) {
    validationMsg.value = `当前总分 ${selectedTotal.value} 分，需恰好 100 分才能保存。`;
    return;
  }
  saving.value = true;
  validationMsg.value = '';
  try {
    // 统一提交来源题 id：后端按题库题复制卷面快照，避免“副本的副本”
    const questionIds = selectedQuestions.value.map((question) => sourceKeyOf(question));
    await updateAdminExam(examId.value, { questionIds, totalScore: 100 });
    await Promise.all([loadExams(), loadQuestions()]);
    showToast('试卷组卷已保存', 'success');
    router.push({ name: 'admin-exams' });
  } catch (error) {
    validationMsg.value = error?.message || '保存失败，请稍后重试。';
  } finally {
    saving.value = false;
  }
};

const goBack = () => router.push({ name: 'admin-exams' });
</script>

<style scoped>
* { margin: 0; padding: 0; box-sizing: border-box; }
button, input { font-family: inherit; }
button { cursor: pointer; }

.paper-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 0;
  overflow: hidden;
}

.paper-head { display: flex; flex-direction: column; gap: 6px; }
.paper-crumbs { display: flex; align-items: center; justify-content: space-between; gap: 12px; font-size: 12px; line-height: 1; }
.crumb-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--app-text-3);
  font-size: 12px;
  line-height: 1.4;
  cursor: pointer;
  transition: color .16s ease;
}
.crumb-link:hover { color: var(--app-accent); }
.crumb-icon { width: 12px; height: 12px; }
.paper-head-main { display: flex; align-items: baseline; gap: 8px; min-width: 0; }
.page-title { font-size: 22px; font-weight: 700; color: var(--app-heading); letter-spacing: -.02em; line-height: 1.25; white-space: nowrap; }
.page-sub {
  min-width: 0;
  font-size: 13px;
  color: var(--app-text-4);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.status-pill {
  flex: none;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.status-pill--draft { color: var(--app-amber-fg); background: var(--app-amber-bg); }
.status-pill--scheduled { color: var(--app-accent-deep); background: var(--app-accent-soft); }
.status-pill--running { color: var(--app-emerald-fg); background: var(--app-emerald-bg); }
.status-pill--ended { color: var(--app-text-3); background: var(--app-surface-2); }

.lock-banner {
  padding: 12px 16px;
  border: 1px solid var(--app-amber-bg);
  border-left: 3px solid var(--app-amber-fg);
  border-radius: 8px;
  background: var(--app-amber-bg);
  color: var(--app-amber-fg);
  font-size: 13px;
}

.paper-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 370px;
  grid-template-rows: minmax(0, 1fr);
  gap: 16px;
  flex: 1;
  min-height: 0;
}
.pool-panel, .selected-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: var(--app-surface);
  overflow: hidden;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex: none;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--app-border);
}
.panel-title { font-size: 16px; font-weight: 700; color: var(--app-heading); }
.panel-sub { margin-top: 3px; font-size: 12px; color: var(--app-text-4); }
.pool-count { font-size: 12px; color: var(--app-text-4); white-space: nowrap; }
.selected-head { align-items: center; }
.clear-btn { border: none; background: none; color: var(--app-text-4); font-size: 12px; }
.clear-btn:hover { color: var(--app-danger, #ef4444); }

.pool-tools {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  flex: none;
  gap: 10px;
  padding: 10px 16px;
  border-bottom: 1px solid var(--app-border);
}
.type-tabs { display: flex; gap: 4px; padding: 3px; border-radius: 8px; background: var(--app-surface-2); }
.type-tab {
  padding: 6px 12px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--app-text-3);
  font-size: 12px;
  transition: all .18s ease;
}
.type-tab:hover { color: var(--app-heading); }
.type-tab--active { color: var(--app-accent-deep); background: var(--app-surface); font-weight: 600; box-shadow: 0 1px 4px rgba(0,0,0,.06); }
.search-box { display: flex; align-items: center; gap: 8px; flex: 1; min-width: 180px; padding: 0 12px; border: 1px solid var(--app-border); border-radius: 8px; background: var(--app-surface-2); }
.search-icon { width: 15px; height: 15px; color: var(--app-text-4); flex: none; }
.search-input { width: 100%; height: 34px; border: none; outline: none; background: transparent; color: var(--app-text); font-size: 13px; }
.random-box { display: flex; align-items: center; gap: 8px; }
.random-input { width: 62px; height: 34px; padding: 0 8px; border: 1px solid var(--app-border); border-radius: 8px; background: var(--app-surface-2); color: var(--app-text); font-size: 13px; text-align: center; }
.btn--sm { padding: 7px 12px; font-size: 12px; }

.pool-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 16px;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
/* 页码条钉在卡片底部，不随题目滚动 */
.pool-pager {
  flex: none;
  padding: 8px 16px;
  border-top: 1px solid var(--app-border);
}
/* 卡片等高，配合 syncPoolPageSize 精确算出一页能放几道 */
.pool-item {
  content-visibility: auto;
  contain-intrinsic-size: auto 60px;
  box-sizing: border-box;
  height: var(--pool-item-h, 60px);
  flex: none;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 8px 12px;
  border: 1px solid var(--app-border);
  border-radius: 10px;
  background: var(--app-surface-2);
  transition: all .18s ease;
}
.pool-item:hover { border-color: var(--app-accent); transform: translateY(-1px); }
.pool-item--added { border-color: var(--app-emerald-fg); background: var(--app-emerald-bg); }
.pool-item-tags { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; flex: none; width: 68px; }
.type-chip { display: inline-block; padding: 3px 8px; border-radius: 6px; font-size: 11px; font-weight: 600; white-space: nowrap; }
.type-chip--single { color: var(--app-accent-deep); background: var(--app-accent-soft); }
.type-chip--multiple { color: var(--app-violet-fg); background: var(--app-violet-bg); }
.type-chip--judgment { color: var(--app-amber-fg); background: var(--app-amber-bg); }
.type-chip--application { color: var(--app-emerald-fg); background: var(--app-emerald-bg); }
.score-chip { font-size: 11px; color: var(--app-text-4); }
.pool-item-body { flex: 1; min-width: 0; }
.question-title { font-size: 13px; line-height: 1.5; color: var(--app-text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.option-preview { margin-top: 4px; font-size: 11px; color: var(--app-text-4); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.add-btn {
  display: inline-flex; align-items: center; gap: 4px; flex: none;
  padding: 7px 12px; border: 1px solid var(--app-accent); border-radius: 8px;
  background: var(--app-accent-soft); color: var(--app-accent-deep); font-size: 12px; font-weight: 600;
  transition: all .18s ease;
}
.add-btn:hover:not(:disabled) { background: var(--app-accent); color: #fff; }
.add-btn:disabled { opacity: .45; cursor: not-allowed; }
.add-btn--added { border-color: var(--app-emerald-fg); background: var(--app-emerald-bg); color: var(--app-emerald-fg); }
.btn-icon { width: 14px; height: 14px; }
.empty-tip { padding: 30px 0; text-align: center; color: var(--app-text-4); font-size: 13px; }

.score-card { padding: 16px 18px; border-bottom: 1px solid var(--app-border); background: var(--app-surface-2); flex: none; }
.score-line { display: flex; align-items: baseline; gap: 6px; }
.score-current { font-size: 30px; font-weight: 700; color: var(--app-accent-deep); }
.score-total { font-size: 14px; color: var(--app-text-3); }
.score-remain { margin-left: auto; font-size: 12px; color: var(--app-text-4); }
.score-track { height: 8px; margin-top: 10px; border-radius: 99px; background: var(--app-border); overflow: hidden; }
.score-fill { height: 100%; border-radius: 99px; background: linear-gradient(90deg, var(--app-accent), var(--app-accent-deep)); transition: width .25s ease; }
.score-fill--done { background: linear-gradient(90deg, var(--app-emerald-fg), #34d399); }
.score-tip { margin-top: 8px; font-size: 11px; color: var(--app-text-4); }

.selected-list { display: flex; flex-direction: column; gap: 8px; padding: 14px 18px; overflow-y: auto; flex: 1; min-height: 0; }
.selected-item { display: flex; align-items: flex-start; gap: 10px; padding: 10px 12px; border: 1px solid var(--app-border); border-radius: 8px; background: var(--app-surface-2); }
.selected-index { flex: none; width: 22px; height: 22px; display: grid; place-items: center; border-radius: 6px; background: var(--app-accent-soft); color: var(--app-accent-deep); font-size: 11px; font-weight: 700; }
.selected-body { flex: 1; min-width: 0; }
.selected-meta { display: flex; align-items: center; gap: 8px; }
.selected-title { margin-top: 5px; font-size: 12px; line-height: 1.5; color: var(--app-text); display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; }
.remove-btn { flex: none; width: 26px; height: 26px; display: grid; place-items: center; border: none; border-radius: 6px; background: transparent; color: var(--app-text-4); }
.remove-btn:hover:not(:disabled) { background: var(--app-danger-bg, #fee2e2); color: var(--app-danger, #ef4444); }
.remove-btn:disabled { opacity: .4; cursor: not-allowed; }
.selected-empty { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; padding: 30px 0; color: var(--app-text-4); }
.selected-empty-icon { width: 38px; height: 38px; display: grid; place-items: center; border-radius: 50%; background: var(--app-surface-2); font-size: 20px; }
.selected-empty p { font-size: 13px; color: var(--app-text-3); }
.selected-empty span { font-size: 11px; }

.selected-footer { display: flex; flex-direction: column; gap: 8px; padding: 14px 18px 18px; border-top: 1px solid var(--app-border); flex: none; }
.btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; padding: 9px 16px; border-radius: 8px; font-size: 13px; font-weight: 600; border: 1px solid transparent; }
.btn--block { width: 100%; }
.btn--primary { background: var(--app-accent); color: #fff; }
.btn--primary:hover:not(:disabled) { background: var(--app-accent-deep); }
.btn--primary:disabled { opacity: .5; cursor: not-allowed; }
.btn--ghost { border-color: var(--app-border); background: transparent; color: var(--app-text-3); }
.btn--ghost:hover:not(:disabled) { border-color: var(--app-accent); color: var(--app-accent); }
.btn--ghost:disabled { opacity: .5; cursor: not-allowed; }
.form-error { color: var(--app-danger, #ef4444); font-size: 12px; line-height: 1.5; }

@media (max-width: 1100px) {
  .paper-layout { grid-template-columns: 1fr; grid-template-rows: auto; flex: none; }
  .paper-page { height: auto !important; overflow: visible; }
  .pool-list { max-height: 58vh; }
  .selected-panel { max-height: 70vh; }
}
@media (max-width: 640px) {
  .page-title { font-size: 20px; }
  .page-sub { display: none; }
}

/* 题目详情弹窗 */
.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(15, 23, 42, .42);
}
.modal {
  display: flex;
  flex-direction: column;
  width: min(680px, 100%);
  max-height: 86vh;
  overflow: hidden;
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 14px;
  box-shadow: 0 24px 60px rgba(15, 23, 42, .24);
}
.modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 15px 20px;
  border-bottom: 1px solid var(--app-border);
}
.modal-title { font-size: 15px; font-weight: 700; color: var(--app-heading); }
.modal-close { display: inline-flex; border: none; background: none; color: var(--app-text-4); cursor: pointer; }
.modal-close:hover { color: var(--app-heading); }
.modal-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 20px;
  overflow-y: auto;
}
.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 20px;
  border-top: 1px solid var(--app-border);
}
.preview-meta { display: flex; align-items: center; gap: 8px; }
.preview-flag { font-size: 11px; font-weight: 600; color: var(--app-emerald-fg); }
.preview-title { font-size: 14px; line-height: 1.7; color: var(--app-text); }
.preview-options { display: flex; flex-direction: column; gap: 6px; margin: 0; padding: 0; list-style: none; }
.preview-option {
  display: flex;
  gap: 10px;
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.6;
  border: 1px solid var(--app-border);
  border-radius: 8px;
  background: var(--app-surface-2);
}
.preview-option--answer { border-color: var(--app-emerald-fg); background: var(--app-emerald-bg); }
.preview-key { flex: none; font-weight: 700; color: var(--app-text-3); }
.preview-text { min-width: 0; color: var(--app-text); }
.preview-block { font-size: 13px; line-height: 1.7; color: var(--app-text-2); }
.preview-label { display: block; margin-bottom: 2px; font-size: 12px; font-weight: 600; color: var(--app-text-4); }
</style>
