<template>
  <div class="admin-evaluations">
    <div class="page-head">
      <div>
        <h1 class="page-title">培训评价</h1>
        <p class="page-sub">学员对课程内容与培训效果的评分、意见与建议，一人一课一条。</p>
      </div>
    </div>

    <div class="overview-strip">
      <div class="overview-item">
        <span class="overview-value">{{ overview.totalCount }}</span>
        <span class="overview-label">评价总数</span>
      </div>
      <div class="overview-item">
        <span class="overview-value">{{ overview.averageRating || '—' }}</span>
        <span class="overview-label">平均分（5 分制）</span>
      </div>
      <div class="overview-item">
        <span class="overview-value">{{ overview.ratedCourses }}</span>
        <span class="overview-label">被评价课程</span>
      </div>
      <div class="overview-item">
        <span class="overview-value">{{ overview.ratedUsers }}</span>
        <span class="overview-label">参与评价学员</span>
      </div>
    </div>

    <div class="filter-toolbar">
      <select v-model="courseFilter" class="filter-select" aria-label="按课程筛选">
        <option value="">全部课程</option>
        <option v-for="item in courseOptions" :key="item.id" :value="String(item.id)">{{ item.title }}</option>
      </select>
      <select v-model="ratingFilter" class="filter-select" aria-label="按评分筛选">
        <option value="">全部评分</option>
        <option v-for="item in distribution" :key="item.rating" :value="String(item.rating)">
          {{ item.rating }} 星（{{ item.count }}）
        </option>
      </select>
      <label class="filter-search">
        <span class="search-icon" aria-hidden="true"></span>
        <input v-model="keyword" class="filter-search-input" type="search" placeholder="工号 / 姓名 / 课程 / 评价内容" aria-label="搜索工号、姓名、课程或评价内容" />
      </label>
      <button v-if="hasFilter" type="button" class="filter-reset" @click="clearFilters">清除筛选</button>
      <span class="filter-count">共 {{ rows.length }} 条</span>
    </div>

    <div class="table-wrap">
      <table class="data-table eval-table">
        <thead>
          <tr>
            <th class="eval-col-user">学员</th>
            <th class="eval-col-course">课程</th>
            <th class="num eval-col-rating">评分</th>
            <th>评价内容</th>
            <th class="eval-col-time">提交时间</th>
            <th class="ops eval-col-ops">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in pagedRows" :key="row.id">
            <td>
              <div class="cell-user">
                <span class="cell-avatar">{{ (row.userName || '?').slice(0, 1) }}</span>
                <div class="eval-user-text">
                  <span class="cell-name">{{ row.userName || '未知学员' }}</span>
                  <span class="cell-meta">{{ row.employeeNo }}<template v-if="row.department"> · {{ row.department }}</template></span>
                </div>
              </div>
            </td>
            <td class="eval-col-course"><span class="eval-course-text">{{ row.courseTitle }}</span></td>
            <td class="num eval-col-rating"><span class="rating-pill">{{ row.rating }} 星</span></td>
            <td class="eval-col-content">
              <p class="eval-content">{{ row.content }}</p>
              <p v-if="row.suggestion" class="eval-suggestion">建议：{{ row.suggestion }}</p>
            </td>
            <td class="cell-muted eval-col-time">{{ row.createdAt }}</td>
            <td class="ops eval-col-ops">
              <div class="row-actions">
                <button class="icon-btn icon-btn--danger" title="删除评价" type="button" @click="askRemove(row)">
                  <Trash2 class="btn-icon" />
                </button>
              </div>
            </td>
          </tr>
          <tr v-if="!pagedRows.length">
            <td colspan="6" class="empty-cell">还没有符合条件的评价</td>
          </tr>
        </tbody>
      </table>
      <AdminPager
        v-model:page="page"
        :total="rows.length"
        :total-pages="totalPages"
      />
    </div>

    <div class="eval-insights">
      <section class="side-card">
        <h2 class="side-title">评分分布</h2>
        <div class="dist-grid">
          <div v-for="item in distribution" :key="item.rating" class="dist-row">
            <span class="dist-star">{{ item.rating }} 星</span>
            <span class="dist-bar"><span class="dist-bar-fill" :style="{ width: `${item.percent}%` }"></span></span>
            <span class="dist-num">{{ item.count }}</span>
          </div>
        </div>
      </section>

      <section class="side-card">
        <h2 class="side-title">好评课程 Top5</h2>
        <p v-if="!topCourses.length" class="side-empty">暂无评价数据</p>
        <ol v-else class="top-list">
          <li v-for="item in topCourses" :key="item.courseId" class="top-item">
            <span class="top-title">{{ item.courseTitle }}</span>
            <span class="top-score">{{ item.averageRating }} 分 · {{ item.evaluationCount }} 人</span>
          </li>
        </ol>
      </section>
    </div>

    <ConfirmDialog
      v-if="removing"
      title="删除评价"
      :subtitle="`确定删除「${removing.userName}」对「${removing.courseTitle}」的评价吗？删除后学员可以重新提交。`"
      :rows="[
        { label: '课程', value: removing.courseTitle },
        { label: '评分', value: `${removing.rating} 星` },
        { label: '提交时间', value: removing.createdAt },
      ]"
      confirm-text="确认删除"
      @confirm="confirmRemove"
      @cancel="removing = null"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { Trash2 } from 'lucide-vue-next';
import AdminPager from '../../components/AdminPager.vue';
import ConfirmDialog from '../../components/ConfirmDialog.vue';
import { useToast } from '../../composables/useToast.js';
import {
  deleteAdminEvaluation,
  fetchAdminEvaluationOverview,
  fetchAdminEvaluations,
  fetchAdminCourses,
} from '../../api/index.js';

const { show: showToast } = useToast();

const rows = ref([]);
const overview = ref({ totalCount: 0, averageRating: 0, ratedCourses: 0, ratedUsers: 0 });
const distribution = ref([5, 4, 3, 2, 1].map((rating) => ({ rating, count: 0, percent: 0 })));
const topCourses = ref([]);
const courseOptions = ref([]);
const keyword = ref('');
const courseFilter = ref('');
const ratingFilter = ref('');
const page = ref(1);
const pageSize = 8;
const removing = ref(null);
const loading = ref(false);

const hasFilter = computed(
  () => Boolean(keyword.value.trim() || courseFilter.value || ratingFilter.value),
);

const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize;
  return rows.value.slice(start, start + pageSize);
});

const totalPages = computed(() => Math.max(1, Math.ceil(rows.value.length / pageSize)));

watch([keyword, courseFilter, ratingFilter], () => {
  page.value = 1;
});
watch(
  () => rows.value.length,
  (total) => {
    const maxPage = Math.max(1, Math.ceil(total / pageSize));
    if (page.value > maxPage) page.value = maxPage;
  },
);

const loadOverview = async () => {
  try {
    const data = await fetchAdminEvaluationOverview();
    overview.value = {
      totalCount: Number(data?.totalCount || 0),
      averageRating: Number(data?.averageRating || 0),
      ratedCourses: Number(data?.ratedCourses || 0),
      ratedUsers: Number(data?.ratedUsers || 0),
    };
    distribution.value = (data?.distribution || []).map((item) => ({
      rating: Number(item.rating || 0),
      count: Number(item.count || 0),
      percent: Number(item.percent || 0),
    }));
    topCourses.value = (data?.topCourses || []).map((item) => ({
      courseId: item.courseId,
      courseTitle: item.courseTitle || '未命名课程',
      averageRating: Number(item.averageRating || 0),
      evaluationCount: Number(item.evaluationCount || 0),
    }));
  } catch (error) {
    showToast(error?.message || '评价统计加载失败', 'error');
  }
};

const loadRows = async () => {
  loading.value = true;
  try {
    const data = await fetchAdminEvaluations({
      keyword: keyword.value.trim() || null,
      courseId: courseFilter.value || null,
      rating: ratingFilter.value || null,
    });
    rows.value = data?.records || [];
  } catch (error) {
    showToast(error?.message || '评价列表加载失败', 'error');
  } finally {
    loading.value = false;
  }
};

const loadCourseOptions = async () => {
  try {
    const data = await fetchAdminCourses();
    courseOptions.value = (data?.records || []).map((item) => ({ id: item.id, title: item.title }));
  } catch {
    courseOptions.value = [];
  }
};

const clearFilters = () => {
  keyword.value = '';
  courseFilter.value = '';
  ratingFilter.value = '';
};

const askRemove = (row) => {
  removing.value = row;
};

const confirmRemove = async () => {
  const target = removing.value;
  if (!target) return;
  try {
    await deleteAdminEvaluation(target.numericId);
    removing.value = null;
    showToast('评价已删除。', 'success');
    await Promise.all([loadRows(), loadOverview()]);
  } catch (error) {
    showToast(error?.message || '删除失败', 'error');
  }
};

let searchTimer = null;
watch(keyword, () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => loadRows(), 250);
});
watch([courseFilter, ratingFilter], () => loadRows());

onMounted(() => {
  loadCourseOptions();
  loadRows();
  loadOverview();
});
</script>

<style scoped>
.admin-evaluations {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.filter-toolbar {
  display: grid;
  grid-template-columns: minmax(170px, 210px) minmax(140px, 170px) minmax(220px, 1fr) auto auto;
  align-items: center;
  gap: 12px;
  min-height: 64px;
  padding: 12px 16px;
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 12px;
}
.filter-select,
.filter-search {
  width: 100%;
  min-width: 0;
  height: 40px;
  color: var(--app-text-2);
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 10px;
}
.filter-select { padding: 0 10px; font-size: 13px; }
.filter-select:focus,
.filter-search:focus-within {
  outline: none;
  border-color: var(--app-accent-strong);
  box-shadow: 0 0 0 3px var(--app-accent-a12);
}
.filter-search { display: flex; align-items: center; gap: 8px; padding: 0 12px; }
.filter-search-input {
  flex: 1;
  min-width: 0;
  height: 100%;
  font-size: 13px;
  color: var(--app-text);
  background: transparent;
  border: 0;
  outline: 0;
}
.filter-search-input::placeholder { color: var(--app-text-5); }
.filter-reset {
  height: 36px;
  padding: 0 12px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--app-text-3);
  background: var(--app-surface);
  border: 1px solid var(--app-border);
  border-radius: 10px;
  white-space: nowrap;
}
.filter-reset:hover { color: var(--app-accent-deep); border-color: var(--app-accent-line); }
.filter-count {
  justify-self: end;
  padding: 7px 11px;
  font-size: 12px;
  font-weight: 600;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  border-radius: 999px;
  white-space: nowrap;
}

.overview-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.data-table tbody td {
  padding: 12px 14px;
  color: var(--app-text);
  border-bottom: 1px solid var(--app-border-soft);
}
.data-table tbody tr:hover td,
.data-table tbody tr:hover .cell-name,
.data-table tbody tr:hover .cell-meta { color: var(--app-accent-deep); }
.cell-user { display: flex; align-items: center; gap: 10px; min-width: 150px; }
.cell-name { font-weight: 600; white-space: nowrap; }
.cell-meta { margin-top: 2px; font-size: 11px; color: var(--app-text-5); white-space: nowrap; }

.eval-insights {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 14px;
  align-items: stretch;
}

.table-wrap { border-radius: 14px; }
.eval-table { table-layout: fixed; width: 100%; }
.eval-col-user { width: 208px; }
.eval-col-course { width: 296px; }
.eval-col-rating { width: 92px; }
.eval-col-time { width: 132px; }
.eval-col-ops { width: 76px; }

.eval-user-text { display: flex; flex-direction: column; line-height: 1.35; }
.eval-col-course {
  font-size: 12.5px;
  color: var(--app-text-2);
}
.eval-course-text {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.45;
}
.rating-pill {
  display: inline-block;
  min-width: 42px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--app-amber-fg);
  background: var(--app-brand-tint);
}
.eval-content {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--app-text-2);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.eval-suggestion {
  margin: 3px 0 0;
  font-size: 11.5px;
  line-height: 1.55;
  color: var(--app-text-4);
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.eval-col-time { font-size: 12px; white-space: nowrap; }

.side-card {
  display: flex;
  flex-direction: column;
  padding: 16px 18px;
  border: 1px solid var(--app-border-soft);
  border-radius: 14px;
  background: var(--app-surface);
}
.side-title {
  margin: 0 0 12px;
  font-size: 13px;
  font-weight: 700;
  color: var(--app-heading);
}
.side-empty { margin: 0; font-size: 12px; color: var(--app-text-4); }
.dist-grid {
  display: grid;
  grid-auto-flow: column;
  grid-template-rows: repeat(3, minmax(0, auto));
  align-content: start;
  gap: 10px 28px;
}
.dist-row {
  display: grid;
  grid-template-columns: 34px minmax(0, 1fr) 30px;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--app-text-3);
}
.dist-bar {
  height: 6px;
  border-radius: 999px;
  background: var(--app-surface-3);
  overflow: hidden;
}
.dist-bar-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--app-brand-hi), var(--app-brand));
}
.dist-num { text-align: right; font-variant-numeric: tabular-nums; color: var(--app-text-4); }
.top-list { margin: 0; padding: 0; list-style: none; }
.top-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 12px;
  line-height: 1.5;
}
.top-item + .top-item { margin-top: 8px; }
.top-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--app-text-2);
}
.top-score { flex: 0 0 auto; color: var(--app-text-4); }

@media (max-width: 1180px) {
  .eval-insights { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 900px) {
  .overview-strip { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .filter-toolbar {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
    row-gap: 10px;
  }
  .filter-search { grid-column: 1 / -1; }
}
@media (max-width: 720px) {
  .dist-grid { grid-template-columns: minmax(0, 1fr); }
  .filter-toolbar { grid-template-columns: minmax(0, 1fr); }
  .filter-count { justify-self: start; }
}
</style>