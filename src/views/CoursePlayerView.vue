<template>
  <div class="player">

    <header class="top-bar">
      <button class="back-btn" type="button" @click="$emit('back')" title="返回课程列表">
        <ArrowLeft class="icon" />
      </button>
      <div class="top-info">
        <div class="top-eyebrow">
        <template v-if="!currentLesson">
          <span class="live live--pending">课程内容尚未准备好</span>
          <span class="sep">·</span>
        </template>
        <span class="eyebrow-lesson">{{ currentLessonLabel }}</span>
        </div>
        <h1 class="page-title">{{ courseTitle }}</h1>
      </div>
      <span class="chip">
        <span class="chip-dot"></span>{{ playerStatusLabel }}
      </span>
    </header>

    <div v-if="loadError" class="player-error">
      <p class="player-error__text">{{ loadError }}</p>
      <button class="player-error__btn" type="button" @click="$emit('back')">返回课程列表</button>
    </div>

    <div class="layout">

      <div class="col-main">
        <div
          class="screen"
          :class="{ 'screen--cursor-active': cursorActive }"
          @mousemove="onScreenMouseMove"
          @mouseleave="onScreenMouseLeave"
        >
          <div class="watermark">{{ watermarkText }}</div>

          <video
            v-if="currentLesson && currentLesson.url"
            ref="videoEl"
            class="video"
            :src="currentLesson.url"
            controls
            @click.stop.prevent="togglePlayback"
            @play="handleVideoPlay"
            @pause="handleVideoPause"
            @timeupdate="handleVideoTimeUpdate"
            @seeked="handleVideoSeeked"
            @loadedmetadata="handleVideoLoaded"
            @ended="handleVideoEnded"
            @error="handleVideoError"
          />

          <button
            v-if="hasVideo"
            type="button"
            class="center-play"
            :class="{ 'center-play--playing': isPlaying }"
            :aria-label="isPlaying ? '暂停' : '播放'"
            @click.stop="togglePlayback"
          >
            <svg v-if="isPlaying" viewBox="0 0 24 24" fill="currentColor" class="center-play__icon">
              <rect x="6" y="4" width="4" height="16" rx="1.5" />
              <rect x="14" y="4" width="4" height="16" rx="1.5" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="currentColor" class="center-play__icon">
              <path d="M8 5v14l11-7z" />
            </svg>
          </button>

          <template v-else>
            <img class="cover" :class="{ 'cover--poster': currentLesson && !hasVideo }" :src="courseCover" alt="" />
            <div v-if="!currentLesson" class="empty-player" role="status">
              <FileText class="empty-player__icon" />
              <strong>课程内容正在准备中</strong>
              <span>当前课程还没有可播放的小节，请稍后再来学习。</span>
            </div>
          </template>
        </div>

        <section v-if="!isSingleLesson" class="video-info">
          <h2 class="vi-title">{{ courseTitle }}</h2>
          <p class="vi-desc">{{ courseSummary }}</p>
          <div class="vi-tags">
            <span class="vi-tag">{{ course?.categoryLabel || '视频课程' }}</span>
            <span class="vi-tag">企业培训</span>
          </div>
        </section>

        <!-- 多视频时保留原详情卡里的「无视频完成」能力 -->
        <section v-if="!isSingleLesson && currentLesson && !hasVideo && !currentLesson.completed" class="card detail-card">
          <div class="card-head">
            <h2 class="card-title"><FileText class="icon icon-blue" /> 课程详情</h2>
          </div>
          <h3 class="detail-title">{{ lessonLabel(currentLesson.name) }}</h3>
          <button class="complete-button" type="button" :disabled="savingProgress" @click="completeCurrentLesson">
            {{ savingProgress ? '正在保存...' : '完成本节并记录学时' }}
          </button>
        </section>
        <section class="bili-panel eval-panel">
          <div class="eval-head">
            <h2 class="eval-head-title">评价</h2>
            <span class="eval-head-count">{{ evaluation.evaluationCount }} 条</span>
          </div>

          <div v-if="!composerOpen" class="eval-mine-bar">
            <span class="eval-avatar eval-avatar--me">
              <img v-if="user && user.avatarUrl" :src="user.avatarUrl" alt="" class="eval-avatar-img" />
              <template v-else>{{ initialOf(user && user.name) }}</template>
            </span>
            <div class="eval-mine-bar-text">
              <span class="eval-mine-bar-tip">你已经评价过这门课</span>
              <span class="eval-mine-bar-stars">
                <span
                  v-for="n in 5"
                  :key="n"
                  class="eval-star"
                  :class="{ 'eval-star--on': n <= evaluation.myRating }"
                >★</span>
                <span class="eval-mine-bar-score">{{ evalRatingWords(evaluation.myRating) }}</span>
              </span>
            </div>
            <button type="button" class="eval-btn eval-btn--ghost eval-mine-bar-btn" @click="focusComposer">
              修改评价
            </button>
          </div>

          <!-- 发表区：头像 + 一行输入框 + 右侧发布按钮，星级显示在下面一行 -->
          <div v-else class="eval-editor">
            <span class="eval-avatar eval-avatar--me">
              <img v-if="user && user.avatarUrl" :src="user.avatarUrl" alt="" class="eval-avatar-img" />
              <template v-else>{{ initialOf(user && user.name) }}</template>
            </span>
            <form class="eval-composer" @submit.prevent="submitEvaluation">
              <div class="eval-input-box">
                <textarea
                  id="eval-content"
                  ref="evalInput"
                  v-model="evalForm.content"
                  class="eval-inline-input"
                  rows="1"
                  maxlength="500"
                  :placeholder="evaluation.myRating ? '补充或修改我发表过的评价…' : '说说这门课讲得怎么样…'"
                  @input="growInput"
                ></textarea>
              </div>

              <p v-if="evalError" class="eval-error">{{ evalError }}</p>

              <div class="eval-composer-foot">
                <div class="eval-rating" role="radiogroup" aria-label="评分">
                  <button
                    v-for="n in 5"
                    :key="n"
                    type="button"
                    class="eval-star-btn"
                    :class="{ 'eval-star-btn--on': n <= evalForm.rating }"
                    :aria-label="`${n} 星`"
                    :aria-checked="n === evalForm.rating"
                    @click="evalForm.rating = n"
                  >★</button>
                </div>
                <span class="eval-rating-text">{{ evalRatingText }}</span>
                <button type="submit" class="eval-btn eval-btn--primary eval-publish" :disabled="evalSubmitting">
                  {{ evalSubmitting ? '提交中...' : (evaluation.myRating ? '保存修改' : '发布') }}
                </button>
              </div>
            </form>
          </div>

          <ul v-if="pageItems.length" ref="evalListRef" class="eval-comments">
            <li v-for="item in pageItems" :key="item.id" class="eval-comment">
              <span class="eval-avatar">
                <img
                  v-if="item.mine ? (user && user.avatarUrl) : item.avatarUrl"
                  :src="item.mine ? user.avatarUrl : item.avatarUrl"
                  alt=""
                  class="eval-avatar-img"
                />
                <template v-else>{{ initialOf(item.mine ? (user && user.name) : item.userName) }}</template>
              </span>
              <div class="eval-comment-body">
                <div class="eval-comment-top">
                  <span class="eval-comment-name">{{ item.mine ? (user && user.name) || '我' : item.userName }}</span>
                  <span v-if="item.mine" class="eval-comment-badge">我的</span>
                </div>
                <p
                  class="eval-comment-text"
                  :class="{ 'eval-comment-text--clamp': !isExpanded(item.id) }"
                  :data-eval-id="String(item.id)"
                >{{ item.content }}</p>
                <div class="eval-comment-foot">
                  <span class="eval-stars" aria-hidden="true">
                    <span
                      v-for="n in 5"
                      :key="n"
                      class="eval-star"
                      :class="{ 'eval-star--on': n <= item.rating }"
                    >★</span>
                  </span>
                  <span class="eval-comment-time">{{ formatEvalTime(item.createdAt) }}</span>
                  <button
                    v-if="isOverflowing(item)"
                    type="button"
                    class="eval-comment-act eval-comment-act--quiet"
                    @click="toggleExpand(item.id)"
                  >{{ isExpanded(item.id) ? '收起' : '展开' }}</button>
                  <button
                    v-if="item.mine"
                    type="button"
                    class="eval-comment-act"
                    @click="focusComposer"
                  >修改</button>
                  <button
                    v-if="item.mine"
                    type="button"
                    class="eval-comment-act eval-comment-act--danger"
                    @click="deleteMyEvaluation"
                  >删除</button>
                </div>
              </div>
            </li>
          </ul>
          <p v-else class="eval-empty">还没有人评价这门课，学完欢迎说说感受。</p>

          <div v-if="totalPages > 1" class="eval-pager">
            <button
              type="button"
              class="eval-pager-btn"
              :disabled="evalPage <= 1"
              aria-label="上一页"
              @click="goEvalPage(evalPage - 1)"
            >‹</button>
            <template v-for="entry in pagerItems" :key="entry.key">
              <span v-if="entry.gap" class="eval-pager-gap">…</span>
              <button
                v-else
                type="button"
                class="eval-pager-btn"
                :class="{ 'eval-pager-btn--on': entry.page === evalPage }"
                :aria-current="entry.page === evalPage"
                @click="goEvalPage(entry.page)"
              >{{ entry.page }}</button>
            </template>
            <button
              type="button"
              class="eval-pager-btn"
              :disabled="evalPage >= totalPages"
              aria-label="下一页"
              @click="goEvalPage(evalPage + 1)"
            >›</button>
          </div>

          <Teleport to="body">
            <div v-if="deleteConfirmOpen" class="eval-dialog-mask" @click.self="closeDeleteConfirm">
              <div class="eval-dialog" role="dialog" aria-modal="true" aria-labelledby="eval-del-title">
                <div class="eval-dialog-head">
                  <span class="eval-dialog-icon">
                    <Delete />
                  </span>
                  <div class="eval-dialog-text">
                    <h3 id="eval-del-title" class="eval-dialog-title">删除这条评价？</h3>
                    <p class="eval-dialog-desc">
                      删除后你的「{{ evalForm.rating }} 星」评价和内容将不再显示，这门课的评分会重新统计。删除后可以重新发表。
                    </p>
                  </div>
                </div>
                <div class="eval-dialog-actions">
                  <button type="button" class="eval-dialog-btn" @click="closeDeleteConfirm">取消</button>
                  <button
                    type="button"
                    class="eval-dialog-btn eval-dialog-btn--danger"
                    :disabled="evalSubmitting"
                    @click="doDeleteEvaluation"
                  >{{ evalSubmitting ? '删除中…' : '删除评价' }}</button>
                </div>
              </div>
            </div>
          </Teleport>
        </section>
      </div>

      <!-- 右栏：始终显示。多视频=选集；单视频=课程信息 + 更多课程 -->
      <aside class="col-side">
        <!-- 多视频才显示选集面板；单视频时右栏只留推荐 -->
        <div v-if="!isSingleLesson" class="bili-panel">
          <div class="bili-panel-head">
            <h2 class="bili-head-title">视频选集</h2>
            <span v-if="totalLessons" class="bili-head-count">{{ currentGlobalIndex }}/{{ totalLessons }}</span>
          </div>

          <p v-if="!flatLessons.length" class="bili-empty">
            这门课还没有小节，请到管理端 · 课程管理里编排目录。
          </p>

          <div ref="episodesBox" class="bili-episodes">
            <div
              v-for="item in flatLessons"
              :key="item.lesson.id"
              class="bili-episode"
              :class="{ 'bili-episode-active': isCurrent(item.ci, item.li) }"
              @click="handleLessonClick(item.ci, item.li)"
            >
              <span class="bili-episode-name" :title="item.lesson.name">{{ lessonLabel(item.lesson.name) }}</span>
              <span class="bili-episode-dur">{{ episodeDuration(item.lesson) }}</span>
            </div>
          </div>
        </div>

        <!-- 单视频课程：课程信息放在推荐列表上方 -->
        <section v-if="isSingleLesson" class="video-info">
          <h2 class="vi-title">{{ courseTitle }}</h2>
          <p class="vi-desc">{{ courseSummary }}</p>
          <div class="vi-tags">
            <span class="vi-tag">{{ course?.categoryLabel || '视频课程' }}</span>
            <span class="vi-tag">企业培训</span>
          </div>
        </section>

        <div class="bili-panel rec-panel">
          <div class="bili-panel-head"><h2 class="bili-head-title">更多课程</h2></div>
          <div class="rec-list">
            <div
              v-for="item in relatedCourses"
              :key="item.id"
              class="rec-item"
              @click="$emit('navigate', 'course-player', { courseId: item.id })"
            >
              <div class="rec-cover"><img :src="item.thumbnail" alt="" /><span>{{ item.lessonCount || '' }}</span></div>
              <div class="rec-text">
                <span class="rec-title">{{ item.title }}</span>
                <span class="rec-up">{{ item.instructor?.name || '云舒艺境' }}</span>
              </div>
            </div>
          </div>
        </div>

      </aside>
    </div>


  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { ArrowLeft, FileText } from 'lucide-vue-next';
import { Delete } from '@element-plus/icons-vue';
import { learnerStore } from '../learnerStore.js';
import {
  fetchCourse,
  fetchCourseEvaluations,
  heartbeatStudySession,
  saveLessonProgress,
  startStudySession as startStudySessionApi,
  stopStudySession as stopStudySessionApi,
  submitCourseEvaluation,
  deleteCourseEvaluation,
} from '../api/index.js';
import { useToast } from '../composables/useToast.js';

const props = defineProps({
  courseId: {
    type: String,
    default: '',
  },
  user: {
    type: Object,
    default: null,
  },
});

defineEmits(['back', 'navigate']);

const isPlaying = ref(false);
const videoEl = ref(null);
const elapsedSeconds = ref(0);
const savingProgress = ref(false);
const { show: showToast } = useToast();

/* ---------------------------------------------------------------- 培训评价 */
const EMPTY_EVALUATION = {
  evaluationCount: 0,
  canEvaluate: false,
  myRating: 0,
  myContent: '',
  mySuggestion: '',
  myUpdatedAt: '',
  list: [],
};
const evaluation = ref({ ...EMPTY_EVALUATION });
const evalInput = ref(null);
const evalSubmitting = ref(false);
const evalError = ref('');
const evalForm = ref({ rating: 5, content: '' });
const EVAL_RATING_TEXT = ['', '很差', '一般', '还行', '满意', '非常满意'];
const evalRatingText = computed(() => EVAL_RATING_TEXT[evalForm.value.rating] || '');

/* 直接铺在视频下方，按哔哩哔哩那样分页展示，每页 10 条 */
const EVAL_PAGE_SIZE = 10;
const evalPage = ref(1);
const expandedIds = ref([]);
const currentUserId = computed(() => Number(props.user?.id || 0));
const evalTimeValue = (item) => {
  const stamp = new Date(String(item?.createdAt || '').replace(' ', 'T')).getTime();
  return Number.isNaN(stamp) ? 0 : stamp;
};
const others = computed(() => (evaluation.value.list || [])
  .filter((item) => Number(item.userId || 0) !== currentUserId.value));
const otherCount = computed(() => others.value.length);
const otherEvaluations = computed(() => others.value.slice()
  .sort((a, b) => evalTimeValue(b) - evalTimeValue(a)));
const myEvaluationItem = computed(() => (evaluation.value.myRating ? {
  id: 'mine',
  mine: true,
  rating: evaluation.value.myRating,
  content: evaluation.value.myContent,
  suggestion: evaluation.value.mySuggestion,
  createdAt: evaluation.value.myUpdatedAt,
} : null));
const allCommentItems = computed(() => {
  const rows = otherEvaluations.value;
  return myEvaluationItem.value ? [myEvaluationItem.value, ...rows] : rows;
});
const totalPages = computed(() => Math.max(1, Math.ceil(allCommentItems.value.length / EVAL_PAGE_SIZE)));
const pageItems = computed(() => {
  const start = (evalPage.value - 1) * EVAL_PAGE_SIZE;
  return allCommentItems.value.slice(start, start + EVAL_PAGE_SIZE);
});
/* 页码：首尾页 + 当前页附近，中间用省略号，跟哔哩哔哩一致 */
const pagerItems = computed(() => {
  const total = totalPages.value;
  const current = evalPage.value;
  const items = [];
  const push = (page) => items.push({ key: 'p' + page, page: page, gap: false });
  const pushGap = (index) => items.push({ key: 'g' + index, page: null, gap: true });
  if (total <= 7) {
    for (let i = 1; i <= total; i += 1) push(i);
    return items;
  }
  push(1);
  if (current > 3) pushGap(1);
  const from = Math.max(2, current - 1);
  const to = Math.min(total - 1, current + 1);
  for (let i = from; i <= to; i += 1) push(i);
  if (current < total - 2) pushGap(2);
  push(total);
  return items;
});
const goEvalPage = (page) => {
  const target = Math.min(Math.max(1, page), totalPages.value);
  if (target === evalPage.value) return;
  evalPage.value = target;
  const box = document.querySelector('.eval-panel');
  if (box) box.scrollIntoView({ behavior: 'smooth', block: 'start' });
};
watch(totalPages, (value) => {
  if (evalPage.value > value) evalPage.value = value;
});
const initialOf = (name) => {
  const text = String(name || '').replace(/\*/g, '').trim();
  return text ? text.slice(0, 1) : '学';
};
/* 是否显示「展开」：按真实排版测量（文字被 4 行截断才显示），不靠字数猜 */
const overflowIds = ref([]);
const evalListRef = ref(null);
const measureOverflow = () => {
  const root = evalListRef.value;
  if (!root) return;
  const found = [];
  root.querySelectorAll('.eval-comment-text').forEach((el) => {
    const id = el.dataset.evalId;
    if (!id) return;
    // 已展开的条目测不到溢出，沿用上一轮判定，避免「收起」按钮消失
    if (!el.classList.contains('eval-comment-text--clamp') && overflowIds.value.includes(id)) {
      found.push(id);
      return;
    }
    // -webkit-line-clamp 下 scrollHeight 不可靠（有时等于可视高度），
    // 直接摘掉截断类量一次真实高度，再戴回去，几行 DOM 的代价可以接受
    el.classList.remove('eval-comment-text--clamp');
    const fullHeight = el.offsetHeight;
    el.classList.add('eval-comment-text--clamp');
    const clampedHeight = el.offsetHeight;
    if (fullHeight - clampedHeight > 1) found.push(id);
  });
  overflowIds.value = Array.from(new Set(found));
};
const isOverflowing = (item) => overflowIds.value.includes(String(item.id));
const isExpanded = (id) => expandedIds.value.includes(id);
const toggleExpand = (id) => {
  expandedIds.value = isExpanded(id)
    ? expandedIds.value.filter((item) => item !== id)
    : [...expandedIds.value, id];
  nextTick(measureOverflow);
};

watch(pageItems, () => {
  nextTick(() => {
    measureOverflow();
    window.setTimeout(measureOverflow, 160);
  });
}, { immediate: true });

const onEvalResize = () => {
  measureOverflow();
};
if (typeof window !== 'undefined') {
  window.addEventListener('resize', onEvalResize);
}

/* 时间按哔哩哔哩评论区的写法展示：2026-12-05 10:20 */
const formatEvalTime = (value) => {
  if (!value) return '';
  const text = String(value).replace('T', ' ');
  const date = new Date(text.replace(' ', 'T'));
  if (Number.isNaN(date.getTime())) return text.slice(0, 16);
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
};

const loadEvaluation = async (courseId) => {
  evaluation.value = { ...EMPTY_EVALUATION };
  expandedIds.value = [];
  evalPage.value = 1;
  if (!courseId) return;
  try {
    const data = await fetchCourseEvaluations(courseId);
    evaluation.value = {
      ...EMPTY_EVALUATION,
      ...data,
      myRating: Number(data?.myRating || 0),
      evaluationCount: Number(data?.evaluationCount || 0),
        list: data?.list || [],
    };
  } catch {
    // 评价加载失败只是少一块内容，不影响看视频
  }
  syncComposer();
};

/* 输入框随内容长高，默认就是一行高度，不主动撑开会话区 */
const growInput = () => {
  const el = evalInput.value;
  if (!el) return;
  const MAX = 88; // 再高就在框内滚动，不往外顶
  el.style.height = 'auto';
  const next = Math.min(el.scrollHeight, MAX);
  el.style.height = next + 'px';
  el.style.overflowY = el.scrollHeight > MAX ? 'auto' : 'hidden';
};

const EVAL_RATING_WORDS = ['', '很差', '一般', '还行', '满意', '非常满意'];
const evalRatingWords = (rating) => EVAL_RATING_WORDS[Number(rating) || 0] || '';

const composerOpen = ref(true);

const syncComposer = (prefill = false, keepOpen = false) => {
  evalForm.value = {
    rating: evaluation.value.myRating || 5,
    content: prefill ? evaluation.value.myContent || '' : '',
  };
  // 已经评过就默认收起，避免看着像「可以再评一次」；用户点「修改」时保持展开
  if (!keepOpen) {
    composerOpen.value = !evaluation.value.myRating;
  }
  nextTick(growInput);
};

/* 点自己那条评价的「修改」时，把光标送进输入框 */
const focusComposer = () => {
  evalError.value = '';
  syncComposer(true, true);
  composerOpen.value = true;
  nextTick(() => {
    const el = evalInput.value;
    if (!el) return;
    el.focus();
    el.setSelectionRange(el.value.length, el.value.length);
    growInput();
  });
};

const deleteConfirmOpen = ref(false);

const deleteMyEvaluation = () => {
  if (!evaluation.value.myRating) return;
  deleteConfirmOpen.value = true;
};

const closeDeleteConfirm = () => {
  deleteConfirmOpen.value = false;
};

const doDeleteEvaluation = async () => {
  evalSubmitting.value = true;
  evalError.value = '';
  try {
    await deleteCourseEvaluation(props.courseId);
    deleteConfirmOpen.value = false;
    showToast('评价已删除。', 'success');
    await loadEvaluation(props.courseId);
  } catch (err) {
    showToast(err?.message || '删除失败，请稍后再试。', 'error');
  } finally {
    evalSubmitting.value = false;
  }
};

const submitEvaluation = async () => {
  const content = String(evalForm.value.content || '').trim();
  if (content.length < 2) {
    evalError.value = '请至少写 2 个字，说说课程内容和培训效果。';
    return;
  }
  evalSubmitting.value = true;
  evalError.value = '';
  const isUpdate = Boolean(evaluation.value.myRating);
  try {
    await submitCourseEvaluation(props.courseId, {
      rating: evalForm.value.rating,
      content,
    });
    showToast(isUpdate ? '评价已更新，感谢反馈。' : '评价已提交，感谢反馈。', 'success');
    await loadEvaluation(props.courseId);
    syncComposer();
    nextTick(measureOverflow);
  } catch (error) {
    evalError.value = error?.message || '评价提交失败，请稍后重试。';
  } finally {
    evalSubmitting.value = false;
  }
};
// 鼠标在播放器上移动时显示控制按钮，停止移动后自动隐藏
const cursorActive = ref(false);
let cursorIdleTimer = null;
let lastProgressSavedAt = 0;
// 观看位置落盘间隔（毫秒）
const PROGRESS_SAVE_INTERVAL_MS = 5000;
let heartbeatTimer = null;
let heartbeatInFlight = false;
let heartbeatRequest = null;
let studySessionId = '';
let studySessionStart = null;
let studySessionStop = null;
let shouldTrackStudy = false;
let studyTrackingErrorShown = false;
let completionInProgress = false;

const listCourse = computed(() => {
  const list = learnerStore.courses || [];
  // 找不到就直接留空：以前会回落到"第一门有课时的课"，
  // 结果页面显示另一门课、进度却按 URL 里的课程提交，学员看到的是"保存失败"。
  return list.find(c => c.id === props.courseId) || null;
});

const loadError = ref('');

// 与后端 last_studied_at 保持同一种本地时间格式，避免 UTC 串和本地串混排导致排序错乱
const localNowString = () => {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
    + `T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
};

const markCourseAsStudying = () => {
  const cachedCourse = learnerStore.courses.find((item) => item.id === props.courseId);
  if (!cachedCourse) return;
  cachedCourse.status = 'studying';
  cachedCourse.statusLabel = '学习中';
  cachedCourse.lastStudiedAt = localNowString();
  cachedCourse.lastStudied = '刚刚';
};

const detail = ref(null);
const course = computed(() => {
  const base = listCourse.value;
  const fetched = detail.value;
  // 缓存列表里没有这门课（下架、或超过列表条数）时，用详情接口返回的数据渲染，
  // 但绝不换成列表里的其它课程。
  if (fetched && (!base || fetched.id === base.id)) return { ...(base || {}), ...fetched };
  return base;
});

const chapters = computed(() => course.value?.syllabus || []);
const totalLessons = computed(() => chapters.value.length);

const flatLessons = computed(() =>
  chapters.value.map((lesson, li) => ({ lesson, ci: 0, li }))
);

const currentGlobalIndex = computed(() => {
  if (!totalLessons.value) return 0;
  return playing.value.li + 1;
});

// 是否真的播到结尾（留 5 秒容差）。后端 30 秒即可把一节标成 completed，
// 不能用 completed 判断「已看完」，否则看几十秒的课会被当成从头再来。
const isFullyWatched = (lesson) => {
  const watched = Number(lesson?.watchedSeconds || 0);
  const duration = Number(lesson?.durationSeconds || 0);
  if (duration > 0) return watched >= duration - 5;
  return Boolean(lesson?.completed) && watched > 0;
};

const positionOfProgress = () => {
  if (!chapters.value.length) return { ci: 0, li: 0 };
  const lessons = chapters.value;
  const watchedLessons = [];
  for (let li = 0; li < lessons.length; li += 1) {
    const lesson = lessons[li];
    const watched = Number(lesson.watchedSeconds || 0);
    if (watched <= 0 && !lesson.lastStudiedAt) continue;
    const ts = lesson.lastStudiedAt ? new Date(lesson.lastStudiedAt).getTime() : 0;
    watchedLessons.push({
      li,
      stamp: Number.isFinite(ts) ? ts : 0,
      watched,
      completed: Boolean(lesson.completed),
      done: isFullyWatched(lesson),
    });
  }
  // 优先用更新时间排序（精确）；旧接口没有时间字段时退化为按观看秒数近似
  const useTimestamp = watchedLessons.some((item) => item.stamp > 0);
  let latest = null;
  for (const item of watchedLessons) {
    const rank = useTimestamp ? item.stamp : item.watched;
    // 排序键相同（如批量导入的时间戳一致）时，优先没真看完的课时
    const better = !latest || rank > latest.rank
      || (rank === latest.rank && latest.done && !item.done);
    if (better) latest = { ...item, rank };
  }
  if (latest) {
    // 以实际播放位置为准：看过但没看到结尾，就应该回到这一节继续，
    // 不能因为后端把「看满门槛」标成 completed 就跳到下一节从头播。
    if (!latest.done) return { ci: 0, li: latest.li };
    // 这一节确实看到结尾了，顺延到下一节
    if (latest.li + 1 < lessons.length) return { ci: 0, li: latest.li + 1 };
    return { ci: 0, li: latest.li };
  }
  // 回退：按已完成课时数定位到下一节
  let completedCount = lessons.filter((lesson) => lesson.completed).length;
  if (completedCount > 0 && completedCount < totalLessons.value) {
    return { ci: 0, li: completedCount };
  }
  // 最后回退：按课程总进度百分比
  const pct = Math.min(100, Math.max(0, Number(course.value?.progress) || 0));
  const remaining = Math.round((totalLessons.value * pct) / 100);
  const idx = Math.min(Math.max(0, remaining), Math.max(0, lessons.length - 1));
  return { ci: 0, li: idx };
};

const progress = ref(positionOfProgress());
const playing = ref({ ...progress.value });
const episodesBox = ref(null);

const clampSpot = (spot) => {
  if (!chapters.value.length) return { ci: 0, li: 0 };
  const li = Math.min(spot.li, Math.max(0, chapters.value.length - 1));
  return { ci: 0, li };
};

watch(chapters, () => {
  progress.value = clampSpot(progress.value);
  playing.value = clampSpot(playing.value);
});

const syncPosition = () => {
  const spot = positionOfProgress();
  progress.value = spot;
  playing.value = { ...spot };
  // 计时基准同步为当前课时已观看秒数，避免初次进入后从 0 覆盖已有进度
  elapsedSeconds.value = Math.floor(Number(chapters.value[spot.li]?.watchedSeconds || 0));
};

watch(
  () => props.courseId,
  async (id) => {
    detail.value = null;
    loadError.value = '';
    evalError.value = '';
    loadEvaluation(id);
    if (!id) {
      loadError.value = '课程不存在或已下架';
      return;
    }
    try {
      detail.value = await fetchCourse(id);
    } catch (error) {
      detail.value = null;
      loadError.value = error?.message || '课程不存在或已下架';
      return;
    }
    if (chapters.value.length) syncPosition();
  },
  { immediate: true },
);

const currentLesson = computed(() => chapters.value[playing.value.li] || null);
const hasVideo = computed(() => !!currentLesson.value?.url);
// 单视频课程：采用专属的宽屏沉浸布局，不再显示「1/1」的选集侧栏
const isSingleLesson = computed(() => totalLessons.value === 1);
const courseTitle = computed(() => course.value?.title || '未命名课程');
const courseSummary = computed(() => course.value?.summary || '管理端还没有填写课程简介。');
const courseCover = computed(
  () => course.value?.thumbnail
    || 'https://images.unsplash.com/photo-1517694712202-14dd9538aa97?auto=format&fit=crop&w=1200&q=80'
);

// 相关课程推荐（排除当前课程，随机取 6 门）
const relatedCourses = computed(() => {
  const list = learnerStore.courses.filter(c => c.published && c.id !== props.courseId);
  // Fisher-Yates 洗牌后取前 6，保证每次进入都可能是不同课程
  const shuffled = [...list];
  for (let i = shuffled.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [shuffled[i], shuffled[j]] = [shuffled[j], shuffled[i]];
  }
  return shuffled.slice(0, 6).map(c => ({
    ...c,
    lessonCount: (c.syllabus || []).length,
  }));
});

const watermarkText = computed(() => {
  const user = props.user;
  if (!user) return '云舒艺境';
  const employeeId = user.employeeId || user.employeeNo || '';
  const name = user.name || '学员';
  return employeeId ? `云舒艺境 · ${name} · 工号 ${employeeId}` : `云舒艺境 · ${name}`;
});

const playerStatusLabel = computed(() => {
  if (!currentLesson.value) return '待编排';
  return '课程学习中';
});
const currentLessonLabel = computed(() => {
  const lesson = currentLesson.value;
  if (!lesson) return '本课尚未编排小节';
  return lessonLabel(lesson.name);
});

const saveCurrentProgress = async (completed = false, seconds = elapsedSeconds.value) => {
  if (savingProgress.value) {
    if (!completed) return null;
    while (savingProgress.value) {
      await new Promise((resolve) => window.setTimeout(resolve, 25));
    }
    return saveCurrentProgress(true, seconds);
  }
  const lesson = currentLesson.value;
  if (!lesson || !props.courseId) return null;

  savingProgress.value = true;
  lastProgressSavedAt = Date.now();
  try {
    const result = await saveLessonProgress(props.courseId, lesson.id, {
      watchedSeconds: Math.max(0, Math.floor(seconds)),
      completed,
    });
    lesson.watchedSeconds = Math.max(lesson.watchedSeconds || 0, Math.floor(seconds));
    lesson.completed = Boolean(result.completed);
    if (detail.value) detail.value.progress = result.progressPercent;
    lastProgressSavedAt = Date.now();
    markCourseAsStudying();
    if (learnerStore.courses) {
      const cachedCourse = learnerStore.courses.find((item) => item.id === props.courseId);
      if (cachedCourse) {
        cachedCourse.progress = result.progressPercent;
        cachedCourse.progressPercent = result.progressPercent;
        cachedCourse.completedLessons = result.completedLessonCount;
        cachedCourse.completedLessonCount = result.completedLessonCount;
      }
    }
    return result;
  } catch (error) {
    showToast(error?.message || '学习进度保存失败，请检查网络后重试。', 'error');
    return null;
  } finally {
    savingProgress.value = false;
  }
};

// 切换分集时旧 <video> 仍可能派发 timeupdate / pause 等事件。
// 必须校验事件来源，否则旧视频的播放时间会被写成新分集的进度，导致新分集从旧时间续播。
const isActiveVideoEvent = (event) => {
  const video = event?.target;
  if (!video || video !== videoEl.value) return false;
  return video.getAttribute('src') === currentLesson.value?.url;
};

// 断点续学：仅从「继续上次学习」入口进来、且是首节课时跳到上次观看位置。
const handleVideoLoaded = (event) => {
  const video = event.target;
  const lesson = currentLesson.value;
  if (!video || !lesson || !isActiveVideoEvent(event)) return;
  const watched = Math.floor(Number(lesson.watchedSeconds || 0));
  const duration = Number(video.duration || lesson.durationSeconds || 0);
  // 看到接近结尾（留 5 秒容差）视为已看完，不回退；没看到结尾就续播
  if (isFullyWatched(lesson) || watched <= 0) return;
  const resumeAt = Math.min(watched, Math.max(0, duration - 5));
  if (resumeAt <= 0) return;
  elapsedSeconds.value = resumeAt;
  try {
    video.currentTime = resumeAt;
  } catch {
    // 某些浏览器在元数据阶段设置 currentTime 会失败，忽略即可
  }
};

const handleVideoTimeUpdate = async (event) => {
  if (!isActiveVideoEvent(event)) return;
  const seconds = Math.floor(event.target.currentTime || 0);
  elapsedSeconds.value = Math.max(elapsedSeconds.value, seconds);
  // 每 5 秒落一次盘：后端允许的涨幅是「距上次上报的流逝时间 + 5 秒」，
  // 5 秒节流既不会触发防刷，也不会像原来那样丢掉十几秒的观看位置。
  if (Date.now() - lastProgressSavedAt >= PROGRESS_SAVE_INTERVAL_MS) {
    await saveCurrentProgress(false, elapsedSeconds.value);
  }
};

const startHeartbeatTimer = () => {
  if (heartbeatTimer !== null) return;
  heartbeatTimer = window.setInterval(async () => {
    if (!studySessionId || heartbeatInFlight) return;
    heartbeatInFlight = true;
    try {
      heartbeatRequest = heartbeatStudySession(studySessionId);
      await heartbeatRequest;
    } catch (error) {
      if (!studyTrackingErrorShown) {
        showToast(error?.message || '学习计时连接中断，请重新播放以继续记录。', 'error');
        studyTrackingErrorShown = true;
      }
      shouldTrackStudy = false;
      studySessionId = '';
      window.clearInterval(heartbeatTimer);
      heartbeatTimer = null;
    } finally {
      heartbeatInFlight = false;
      heartbeatRequest = null;
    }
  }, 15000);
};

const startStudySession = async () => {
  if (!currentLesson.value || currentLesson.value.completed) return;
  shouldTrackStudy = true;
  if (studySessionId) return;
  if (studySessionStart) return studySessionStart;

  const sessionId = crypto.randomUUID();
  studySessionStart = (async () => {
    try {
      await startStudySessionApi(props.courseId, currentLesson.value.id, sessionId);
      studySessionId = sessionId;
      studyTrackingErrorShown = false;
      markCourseAsStudying();
      if (shouldTrackStudy) {
        startHeartbeatTimer();
      } else {
        studySessionId = '';
        await stopStudySessionApi(sessionId);
      }
    } catch (error) {
      shouldTrackStudy = false;
      showToast(error?.message || '学习计时启动失败，请稍后重试。', 'error');
    } finally {
      studySessionStart = null;
    }
  })();
  return studySessionStart;
};

const stopStudySession = async () => {
  shouldTrackStudy = false;
  if (heartbeatTimer !== null) {
    window.clearInterval(heartbeatTimer);
    heartbeatTimer = null;
  }
  if (studySessionStop) return studySessionStop;

  studySessionStop = (async () => {
    if (studySessionStart) await studySessionStart;
    if (heartbeatRequest) {
      try {
        await heartbeatRequest;
      } catch (error) {
        if (!studyTrackingErrorShown) {
          showToast(error?.message || '学习计时连接中断，请重新播放以继续记录。', 'error');
          studyTrackingErrorShown = true;
        }
      }
    }
    if (!studySessionId) return;

    const sessionId = studySessionId;
    studySessionId = '';
    try {
      await stopStudySessionApi(sessionId);
    } catch (error) {
      showToast(error?.message || '学习计时结束保存失败，请检查网络。', 'error');
    }
  })();

  try {
    await studySessionStop;
  } finally {
    studySessionStop = null;
  }
};

const handleVideoPlay = (event) => {
  if (!isActiveVideoEvent(event)) return;
  isPlaying.value = true;
  void startStudySession();
};

const togglePlayback = async () => {
  // 已看完的课时允许重播复习；重播不再累计学时、不再改写完成状态。
  if (!currentLesson.value || !hasVideo.value) return;
  const video = videoEl.value;
  if (!video) return;
  if (video.paused || video.ended) {
    try {
      await video.play();
    } catch (error) {
      reportVideoLoadError(error);
    }
  } else {
    video.pause();
  }
};

// 鼠标移动时显示按钮，并重置隐藏定时器
const onScreenMouseMove = () => {
  cursorActive.value = true;
  if (cursorIdleTimer) {
    window.clearTimeout(cursorIdleTimer);
  }
  cursorIdleTimer = window.setTimeout(() => {
    cursorActive.value = false;
  }, 1200);
};

const onScreenMouseLeave = () => {
  cursorActive.value = false;
  if (cursorIdleTimer) {
    window.clearTimeout(cursorIdleTimer);
    cursorIdleTimer = null;
  }
};

const handleVideoSeeked = (event) => {
  if (!isActiveVideoEvent(event)) return;
  // 拖动进度条时立刻落盘，别等下一次 5 秒节流
  const seconds = Math.floor(event.target.currentTime || 0);
  if (seconds <= 0) return;
  elapsedSeconds.value = Math.max(elapsedSeconds.value, seconds);
  void saveCurrentProgress(false, elapsedSeconds.value);
};

const handleVideoPause = async (event) => {
  if (!isActiveVideoEvent(event)) return;
  isPlaying.value = false;
  await stopStudySession();
  const seconds = Math.floor(event.target.currentTime || 0);
  elapsedSeconds.value = Math.max(elapsedSeconds.value, seconds);
  if (elapsedSeconds.value > 0) {
    await saveCurrentProgress(false, elapsedSeconds.value);
  }
};

const handleVideoEnded = async (event) => {
  if (!isActiveVideoEvent(event)) return;
  isPlaying.value = false;
  await completeCurrentLesson();
  await playNextLesson();
};

const playNextLesson = async () => {
  const { li } = playing.value;
  const nextLi = li + 1;
  if (nextLi >= chapters.value.length) return;
  playing.value = { ci: 0, li: nextLi };
  elapsedSeconds.value = Math.floor(Number(chapters.value[nextLi]?.watchedSeconds || 0));
  videoErrorLessonId = '';
  await nextTick();
  if (videoEl.value) {
    try {
      await videoEl.value.play();
    } catch {

    }
  }
};

let videoErrorLessonId = '';
const reportVideoLoadError = (error) => {
  const id = currentLesson.value?.id || '';
  if (id && videoErrorLessonId === id) return;
  videoErrorLessonId = id;
  showToast(error?.message || '本节视频加载失败，请检查片源或稍后重试。', 'error');
};

const handleVideoError = (event) => {
  if (!isActiveVideoEvent(event)) return;
  isPlaying.value = false;
  void stopStudySession();
  reportVideoLoadError();
};

const completeCurrentLesson = async () => {
  if (!currentLesson.value || currentLesson.value.completed || completionInProgress) return;
  completionInProgress = true;
  isPlaying.value = false;
  try {
    await stopStudySession();
    const result = await saveCurrentProgress(true, elapsedSeconds.value);
    if (result) {
      const lessonIndex = playing.value.li + 1;
      if (lessonIndex < chapters.value.length) {
        progress.value = { ci: 0, li: lessonIndex };
      } else {
        progress.value = { ...playing.value };
      }
    }
  } finally {
    completionInProgress = false;
  }
};

const isCurrent = (ci, li) => playing.value.ci === ci && playing.value.li === li;

const lessonLabel = (name) => String(name || '').replace(/^\d+\.\d+\s*/, '');

const formatDuration = (seconds) => {
  const total = Number(seconds);
  if (!Number.isFinite(total) || total <= 0) return '--:--';
  const minutes = Math.floor(total / 60);
  const secs = Math.round(total % 60);
  return `${String(minutes).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
};
const episodeDuration = (lesson) => formatDuration(lesson.durationSeconds);

const openLesson = async (ci, li) => {
  if (savingProgress.value || completionInProgress) return;
  isPlaying.value = false;
  await stopStudySession();
  if (elapsedSeconds.value > 0) {
    await saveCurrentProgress(false, elapsedSeconds.value);
  }
  playing.value = { ci, li };
  videoErrorLessonId = '';
  // 切换课时后，计时基准重置为该课时已观看的时长，避免沿用上一课时的秒数
  elapsedSeconds.value = Math.floor(Number(chapters.value[li]?.watchedSeconds || 0));

  await nextTick();
  if (videoEl.value) {
    try {
      await videoEl.value.play();
    } catch {

    }
  }
};

const handleLessonClick = (ci, li) => {
  if (isCurrent(ci, li)) {

    if (hasVideo.value) void togglePlayback();
    return;
  }
  void openLesson(ci, li);
};

const revealActiveEpisode = async () => {
  await nextTick();
  const box = episodesBox.value;
  const active = box?.querySelector('.bili-episode-active');
  if (!box || !active) return;
  const boxRect = box.getBoundingClientRect();
  const activeRect = active.getBoundingClientRect();
  const top = box.scrollTop + activeRect.top - boxRect.top - 4;
  box.scrollTo({ top: Math.max(0, top), behavior: 'smooth' });
};

watch(
  () => currentLesson.value?.id,
  () => {
    elapsedSeconds.value = Number(currentLesson.value?.watchedSeconds) || 0;
    lastProgressSavedAt = 0;
    void revealActiveEpisode();
  },
  { immediate: true, flush: 'post' },
);

watch(isPlaying, (playingNow) => {
  if (playingNow) void revealActiveEpisode();
  if (!playingNow || !currentLesson.value || currentLesson.value.completed) {
    void stopStudySession();
    return;
  }
  void startStudySession();
});

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('resize', onEvalResize);
  }
  if (cursorIdleTimer) {
    window.clearTimeout(cursorIdleTimer);
    cursorIdleTimer = null;
  }
  void stopStudySession();
  // 退出时以播放器的真实位置为准落盘。已完成（看满 30 秒门槛）的课时同样要存，
  // 否则断点会停在最后一次 15 秒节流的时刻，重进就退回十几秒。
  const liveSeconds = Math.max(
    elapsedSeconds.value,
    Math.floor(Number(videoEl.value?.currentTime) || 0),
  );
  if (liveSeconds > 0 && currentLesson.value) {
    saveCurrentProgress(false, liveSeconds);
  }
});
</script>

<style scoped>

.player {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-bottom: 48px;
  color: var(--app-text);
  animation: fade-in 0.2s ease both;
}

@keyframes fade-in {
  from { opacity: 0; transform: translateY(4px); }
  to   { opacity: 1; transform: none; }
}

.icon { width: 18px; height: 18px; flex-shrink: 0; }
.icon-small { width: 14px; height: 14px; }
.icon-fill { fill: currentColor; }
.icon-blue { color: var(--app-accent-strong); }
.icon-green { color: var(--app-emerald-fg); }

.player-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 20px;
  border: 1px solid var(--app-danger-line, #f0c2c2);
  border-radius: 14px;
  background: var(--app-danger-soft, #fdf1f1);
  color: var(--app-danger, #b42323);
}

.player-error__text {
  margin: 0;
  font-size: 14px;
  font-weight: 500;
}

.player-error__btn {
  flex: none;
  padding: 8px 16px;
  border: 1px solid currentColor;
  border-radius: 10px;
  background: transparent;
  color: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.player-error__btn:hover {
  background: rgba(180, 35, 35, 0.08);
}

.top-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
  background: linear-gradient(135deg, var(--app-surface) 0%, var(--app-accent-soft) 160%);
  border: 1px solid var(--app-border-soft);
  border-radius: 18px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
}

.back-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 38px;
  height: 38px;
  padding: 0;
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: var(--app-surface);
  color: var(--app-text-3);
  cursor: pointer;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
  transition: background-color 0.18s ease, border-color 0.18s ease,
    color 0.18s ease, transform 0.18s ease;
}
.back-btn:hover {
  border-color: var(--app-accent-border);
  background: var(--app-accent-soft);
  color: var(--app-accent-deep);
  transform: translateX(-2px);
}
.back-btn:active { transform: translateX(0); }

.top-info { min-width: 0; flex: 1; }

.top-eyebrow {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: var(--app-text-4);
  line-height: 1.4;
}
.eyebrow-lesson {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 42vw;
}

.page-title {
  margin: 4px 0 0;
  font-size: clamp(16px, 1.35vw, 20px);
  font-weight: 800;
  letter-spacing: -0.01em;
  color: var(--app-heading);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sep { color: var(--app-text-6); }

.live {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: var(--app-emerald-fg);
  white-space: nowrap;
}
.live--pending { color: var(--app-text-4); }

.chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  padding: 6px 12px;
  border: 1px solid var(--app-accent-line);
  border-radius: 999px;
  background: var(--app-accent-soft);
  color: var(--app-accent-deep);
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
  flex-shrink: 0;
}

.chip-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--app-accent-strong);
}

.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
/* B 站式两栏：播放器 + 右侧信息/推荐。阈值放在内容区常见宽度，保证侧栏常驻 */
@media (min-width: 760px) {
  .layout { grid-template-columns: minmax(0, 1fr) minmax(260px, 0.42fr); }
  /* 右栏不做吸附：和视频框一起随页面滚走（跟哔哩哔哩一致） */
.col-side {
  align-self: start;
  min-width: 0;
}
}

/* 单视频课程：单列满宽，不留空列 */

.col-main, .col-side {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

.screen {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  border-radius: 18px;
  background: radial-gradient(130% 130% at 12% 0%, #1b3455 0%, #0b132b 55%, #060b18 100%);
  box-shadow:
    0 26px 48px -26px rgba(8, 25, 58, 0.6),
    inset 0 1px 0 rgba(255, 255, 255, 0.06);
}

.watermark {
  position: absolute;
  top: 14px;
  right: 16px;
  z-index: 10;
  padding: 5px 11px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 999px;
  background: rgba(6, 12, 24, 0.46);
  backdrop-filter: blur(8px);
  font-family: 'SFMono-Regular', Consolas, monospace;
  font-size: 10.5px;
  letter-spacing: 0.02em;
  color: rgba(255, 255, 255, 0.62);
  user-select: none;
  pointer-events: none;
}

.video {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  background: #060b18;
}

/* 中央播放/暂停按钮 */
.center-play {
  position: absolute;
  top: 50%;
  left: 50%;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 76px;
  height: 76px;
  transform: translate(-50%, -50%);
  border: 0;
  border-radius: 50%;
  background: rgba(15, 23, 42, 0.72);
  color: #fff;
  cursor: pointer;
  opacity: 0;
  box-shadow:
    0 8px 24px rgba(0, 0, 0, 0.35),
    inset 0 1px 0 rgba(255, 255, 255, 0.18);
  transition: opacity 0.2s ease, transform 0.2s ease, background 0.2s ease;
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}

.center-play__icon {
  width: 34px;
  height: 34px;
  filter: drop-shadow(0 2px 4px rgba(0, 0, 0, 0.4));
}

.center-play:hover {
  background: rgba(15, 23, 42, 0.86);
  transform: translate(-50%, -50%) scale(1.05);
}

/* 暂停时始终显示播放键；播放中仅鼠标移动时显示，停止移动自动隐藏 */
.center-play:not(.center-play--playing),
.screen--cursor-active .center-play {
  opacity: 1;
}

.cover {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: 0.32;
}

.cover--poster {
  opacity: 0.75;
}

.empty-player {
  position: absolute;
  inset: 0;
  z-index: 5;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 24px;
  background: rgba(6, 11, 24, 0.58);
  color: #f8fafc;
  text-align: center;
}
.empty-player__icon {
  width: 30px;
  height: 30px;
  color: #7dd3fc;
}
.empty-player strong { font-size: 16px; }
.empty-player span {
  max-width: 360px;
  color: rgba(248, 250, 252, 0.76);
  font-size: 12px;
  line-height: 1.6;
}

.card {
  padding: 20px 22px;
  background: var(--app-surface);
  border: 1px solid var(--app-border-soft);
  border-radius: 18px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-size: 14px;
  font-weight: 700;
  color: var(--app-heading);
}
.card-title .icon { width: 16px; height: 16px; }

.card-badge {
  padding: 3px 9px;
  border: 1px solid var(--app-border);
  border-radius: 999px;
  background: var(--app-surface-2);
  color: var(--app-text-4);
  font-size: 10.5px;
  font-weight: 600;
  white-space: nowrap;
}

.detail-title {
  margin: 0 0 8px;
  font-size: 15.5px;
  font-weight: 700;
  color: var(--app-text);
}

.detail-text {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.75;
  color: var(--app-text-4);
}

.complete-button {
  margin-top: 16px;
  padding: 10px 16px;
  border: 0;
  border-radius: 11px;
  background: linear-gradient(135deg, var(--app-accent), var(--app-accent-strong));
  color: var(--app-on-accent-solid);
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 10px 18px -12px var(--app-accent-strong);
  transition: transform 0.16s ease, box-shadow 0.16s ease, filter 0.16s ease;
}
.complete-button:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.04);
  box-shadow: 0 14px 22px -12px var(--app-accent-strong);
}

.complete-button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
  box-shadow: none;
}

/* ===== B 站风格：播放器下方视频信息 ===== */
.video-info {
  display: flex; flex-direction: column; gap: 14px;
  padding: 4px 2px;
}
.vi-title {
  margin: 0; font-size: 19px; font-weight: 700; line-height: 1.5;
  color: var(--app-heading);
}
.vi-desc {
  margin: 0; font-size: 13px; line-height: 1.8; color: var(--app-text-3);
  display: -webkit-box; -webkit-line-clamp: 2; line-clamp: 2;
  -webkit-box-orient: vertical; overflow: hidden;
}
.vi-tags { display: flex; gap: 8px; flex-wrap: wrap; }
.vi-tag {
  padding: 4px 11px; border-radius: 6px;
  background: var(--app-surface-2); color: var(--app-text-3); font-size: 12px;
}

/* 侧栏：单视频课程信息卡 */

/* 侧栏：更多课程推荐（B 站右栏视频卡片） */
.rec-panel { margin-top: 16px; }
.rec-list { display: flex; flex-direction: column; gap: 10px; padding: 4px 0; }
.rec-item { display: flex; gap: 10px; cursor: pointer; padding: 4px; border-radius: 8px; transition: background .16s ease; }
.rec-item:hover { background: var(--app-surface-2); }
.rec-cover { position: relative; width: 128px; flex-shrink: 0; aspect-ratio: 16/9; border-radius: 6px; overflow: hidden; background: var(--app-surface-3); }
.rec-cover img { width: 100%; height: 100%; object-fit: cover; display: block; }
.rec-cover span { position: absolute; right: 4px; bottom: 4px; padding: 1px 5px; border-radius: 3px; background: rgba(0,0,0,.6); color: #fff; font-size: 10px; }
.rec-text { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
.rec-title { font-size: 12.5px; line-height: 1.45; color: var(--app-text); display: -webkit-box; -webkit-line-clamp: 2; line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.rec-up { font-size: 11px; color: var(--app-text-4); }

.bili-panel {
  overflow: hidden;
  border: 1px solid var(--app-border-soft);
  border-radius: 14px;
  background: var(--app-surface);
}

.bili-panel-head {
  display: flex;
  align-items: baseline;
  gap: 7px;
  padding: 14px 16px 10px;
}
.bili-head-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--app-heading);
}
.bili-head-count {
  font-family: 'SFMono-Regular', Consolas, monospace;
  font-size: 14px;
  font-weight: 700;
  color: var(--app-text-3);
}

.bili-empty {
  padding: 12px 16px 16px;
  font-size: 12px;
  color: var(--app-text-4);
}

.bili-episodes {
  max-height: 312px;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 4px 0 8px;
  scrollbar-width: thin;
  scrollbar-color: var(--app-border) transparent;
}
.bili-episodes::-webkit-scrollbar { width: 6px; }
.bili-episodes::-webkit-scrollbar-track { background: transparent; }
.bili-episodes::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: var(--app-border);
}
.bili-episodes::-webkit-scrollbar-thumb:hover { background: var(--app-text-6); }
.bili-episode {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 16px;
  font-size: 12.5px;
  color: var(--app-text-3);
  cursor: pointer;
  transition: background-color 0.15s ease;
}
.bili-episode:hover { background: var(--app-surface-2); }
.bili-episode-active { background: var(--app-accent-soft); color: var(--app-accent-deep); }
.bili-episode-active:hover { background: var(--app-accent-soft); }
.bili-episode-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.bili-episode-active .bili-episode-name { font-weight: 700; color: var(--app-accent-deep); }
.bili-episode-dur {
  font-family: 'SFMono-Regular', Consolas, monospace;
  font-size: 13px;
  font-weight: 600;
  color: var(--app-text-3);
  flex: 0 0 auto;
}

/* ------------------------------------------------- 培训评价（哔哩哔哩评论区式） */
.eval-panel { margin-top: 16px; padding-bottom: 6px; }

.eval-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 16px 20px 8px;
}
.eval-head-title { margin: 0; font-size: 16px; font-weight: 700; color: var(--app-heading); }
.eval-head-count { font-size: 12.5px; color: var(--app-text-5); }
.eval-tabs { display: flex; gap: 16px; margin-left: 12px; }
.eval-tab {
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  font-size: 13px;
  color: var(--app-text-4);
  cursor: pointer;
  transition: color 0.15s ease;
}
.eval-tab:hover { color: var(--app-text-2); }
.eval-tab--on { color: var(--app-text-1); font-weight: 600; }

/* 头像 */
.eval-avatar {
  flex: 0 0 auto;
  width: 48px;
  height: 48px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  user-select: none;
}
.eval-avatar-img { width: 100%; height: 100%; border-radius: 50%; object-fit: cover; display: block; }
.eval-avatar--me { box-shadow: inset 0 0 0 1px var(--app-accent-border); }

/* 发表入口 */
.eval-editor { display: flex; align-items: flex-start; gap: 14px; padding: 2px 20px 20px; }

/* 发表区：一整块浅底书写区，聚焦时整块高亮，输入框本身无边框、无滚动条 */
.eval-composer {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.eval-input-box {
  display: flex;
  padding: 8px 12px;
  border: 1px solid var(--app-border-soft);
  border-radius: 12px;
  background: var(--app-surface);
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}
.eval-input-box:focus-within {
  border-color: var(--app-accent-border);
  box-shadow: 0 0 0 3px var(--app-accent-soft);
}
.eval-composer-row { display: flex; align-items: flex-start; gap: 12px; }
.eval-inline-input {
  flex: 1 1 auto;
  min-width: 0;
  height: 42px;
  max-height: 88px;
  padding: 10px 0;
  border: 0;
  background: transparent;
  color: var(--app-text-1);
  font-family: inherit;
  font-size: 14px;
  line-height: 22px;
  resize: none;
  overflow-y: hidden;
  scrollbar-width: thin;
}
.eval-inline-input::-webkit-scrollbar { width: 6px; }
.eval-inline-input::-webkit-scrollbar-thumb { background: var(--app-border); border-radius: 999px; }
.eval-inline-input::-webkit-scrollbar-track { background: transparent; }
.eval-inline-input:focus { outline: none; }
.eval-inline-input::placeholder { color: var(--app-text-5); }
.eval-composer .eval-publish {
  flex: 0 0 auto;
  height: 42px;
  min-width: 76px;
  padding: 0 18px;
  border-radius: 9px;
  font-size: 13.5px;
}

.eval-composer-foot { display: flex; align-items: center; gap: 8px; }
.eval-composer-foot .eval-publish { margin-left: auto; }
.eval-rating { display: flex; align-items: center; gap: 1px; margin-left: -2px; }
.eval-star-btn {
  border: none;
  background: none;
  padding: 0 1px;
  font-size: 18px;
  line-height: 1;
  color: var(--app-border);
  cursor: pointer;
  transition: color 0.12s ease, transform 0.12s ease;
}
.eval-star-btn:hover { transform: translateY(-1px); }
.eval-star-btn--on { color: #f0a020; }
.eval-rating-text { margin-left: 8px; font-size: 12.5px; font-weight: 600; color: var(--app-text-3); }


.eval-error {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  font-size: 12.5px;
  color: var(--app-red-600);
}
.eval-error::before {
  content: "!";
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--app-red-600);
  color: #ffffff;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
}

.eval-btn {
  height: 30px;
  padding: 0 14px;
  border: 1px solid transparent;
  border-radius: 6px;
  font: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}
.eval-btn--primary { background: var(--app-accent); color: var(--app-on-accent-solid); }
.eval-btn--primary:hover:not(:disabled) { background: var(--app-accent); filter: brightness(1.06); color: var(--app-on-accent-solid); }
.eval-btn--primary:focus-visible { outline: 2px solid var(--app-accent-strong); outline-offset: 2px; }
.eval-btn--primary:disabled { opacity: 0.6; cursor: default; }
.eval-btn--ghost { background: var(--app-surface); border-color: var(--app-border); color: var(--app-text-3); }
.eval-btn--ghost:hover:not(:disabled) { border-color: var(--app-accent-border); color: var(--app-accent-deep); }
.eval-btn--ghost:disabled { opacity: 0.45; cursor: default; }

/* 评论条目 */
.eval-comments {
  list-style: none;
  margin: 0;
  padding: 2px 20px 4px;
  border-top: 1px solid var(--app-border-soft);
}
.eval-comment {
  display: flex;
  gap: 16px;
  padding: 18px 0;
  border-top: 1px solid var(--app-border-soft);
}
.eval-comment:first-child { border-top: none; }
.eval-comment-body { flex: 1 1 auto; min-width: 0; }
.eval-comment-top { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.eval-comment-name { font-size: 13.5px; font-weight: 600; color: var(--app-text-2); }
.eval-comment-badge {
  padding: 0 4px;
  border-radius: 3px;
  font-size: 10px;
  font-weight: 700;
  line-height: 15px;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
}
.eval-comment-text {
  margin: 5px 0 0;
  font-size: 14.5px;
  line-height: 1.72;
  color: var(--app-text-2);
  overflow-wrap: anywhere;
}
.eval-comment-text--clamp {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 4;
  overflow: hidden;
}
.eval-comment-text--full { white-space: pre-wrap; }

.eval-comment-toggle {
  margin-top: 2px;
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  font-size: 13px;
  color: var(--app-text-4);
  cursor: pointer;
}
.eval-comment-toggle:hover { color: var(--app-accent-deep); }
.eval-comment-foot {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 8px;
  font-size: 13px;
  color: var(--app-text-5);
}
.eval-stars { display: inline-flex; gap: 1px; line-height: 1; }
.eval-star { font-size: 13px; color: var(--app-border); }
.eval-star--on { color: #f5a623; }
.eval-comment-time { color: var(--app-text-5); }
.eval-comment-act {
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  font-size: 13px;
  color: var(--app-text-4);
  cursor: pointer;
  transition: color 0.15s ease;
}
.eval-comment-act:hover { color: var(--app-accent-deep); }
.eval-comment-act--quiet { color: var(--app-text-5); }
.eval-comment-act--danger { color: var(--app-red-600, #d64545); }
.eval-comment-act--danger:hover { color: var(--app-red-600, #d64545); text-decoration: underline; }

.eval-mine-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border: 1px solid var(--app-border-soft);
  border-radius: 12px;
  background: var(--app-surface-2, var(--app-wash-hover));
}

.eval-mine-bar-text {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1;
}

.eval-mine-bar-tip {
  font-size: 13px;
  color: var(--app-text-3);
}

.eval-mine-bar-stars {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.eval-mine-bar-score {
  margin-left: 4px;
  font-size: 12.5px;
  color: var(--app-text-4);
}

.eval-mine-bar-btn {
  flex: 0 0 auto;
  height: 30px;
  padding: 0 14px;
  font-size: 13px;
  border-radius: 8px;
}

.eval-dialog-mask {
  position: fixed;
  inset: 0;
  z-index: 1300;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(12, 22, 34, 0.46);
  animation: eval-mask-in .16s ease-out;
}

.eval-dialog {
  width: 100%;
  max-width: 432px;
  padding: 20px 22px 18px;
  border-radius: 16px;
  border: 1px solid var(--app-border-soft, #e2e9f1);
  background: var(--app-surface, #fff);
  box-shadow: 0 24px 56px rgba(15, 30, 51, 0.28);
  animation: eval-dialog-in .2s cubic-bezier(.22, .61, .36, 1);
}

.eval-dialog-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.eval-dialog-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 11px;
  background: color-mix(in srgb, var(--app-red-600, #d64545) 12%, transparent);
  color: var(--app-red-600, #d64545);
}

.eval-dialog-icon svg { width: 17px; height: 17px; }

.eval-dialog-text { min-width: 0; }

.eval-dialog-title {
  margin: 2px 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--app-text-1);
  line-height: 1.3;
}

.eval-dialog-desc {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--app-text-4);
}

.eval-dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 18px;
}

.eval-dialog-btn {
  height: 34px;
  padding: 0 18px;
  border-radius: 9px;
  border: 1px solid var(--app-border, #d6e0ea);
  background: var(--app-surface, #fff);
  font-size: 13px;
  font-weight: 500;
  color: var(--app-text-2);
  cursor: pointer;
  transition: background-color .15s ease, border-color .15s ease, color .15s ease;
}

.eval-dialog-btn:hover { border-color: var(--app-accent-border, #9fd2f0); color: var(--app-accent-deep, #005576); }

.eval-dialog-btn--danger {
  border-color: transparent;
  /* 破坏性操作固定用可读的深红：白字对比度 6.4，浅色/曜黑主题都成立 */
  background: #c62828;
  color: #fff;
}

.eval-dialog-btn--danger:hover {
  border-color: transparent;
  background: #a51f1f;
  color: #fff;
}

.eval-dialog-btn:disabled { opacity: .6; cursor: default; }

@keyframes eval-dialog-in {
  from { opacity: 0; transform: translateY(10px) scale(.98); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

@keyframes eval-mask-in {
  from { opacity: 0; }
  to { opacity: 1; }
}
.eval-comment-act--quiet:hover { color: var(--app-text-3); }
.eval-comment-foot .eval-comment-act--quiet { margin-left: auto; }
.eval-empty {
  margin: 0;
  padding: 20px 20px 24px;
  border-top: 1px solid var(--app-border-soft);
  font-size: 13px;
  color: var(--app-text-4);
}

/* 分页（哔哩哔哩式页码） */
.eval-pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 4px 20px 18px;
}
.eval-pager-btn {
  min-width: 32px;
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--app-border-soft);
  border-radius: 6px;
  background: var(--app-surface);
  font: inherit;
  font-size: 13px;
  color: var(--app-text-3);
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background 0.15s ease;
}
.eval-pager-btn:hover:not(:disabled) { border-color: var(--app-accent-border); color: var(--app-accent-deep); }
.eval-pager-btn:disabled { opacity: 0.4; cursor: default; }
.eval-pager-btn--on {
  border-color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  color: var(--app-accent-deep);
  font-weight: 700;
}
.eval-pager-gap { color: var(--app-text-5); font-size: 13px; }

@media (max-width: 640px) {
  .top-bar { padding: 14px; gap: 10px; }
  .eyebrow-lesson { display: none; }
  .chip { display: none; }
  .card { padding: 16px; }
}
</style>
