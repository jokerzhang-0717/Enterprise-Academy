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

      <!-- 左栏：播放器 + 视频信息（B 站结构） -->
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
            @loadedmetadata="handleVideoLoaded"
            @ended="handleVideoEnded"
            @error="handleVideoError"
          />

          <!-- 中央播放/暂停按钮 -->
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

        <!-- 视频信息区：多视频时跟在播放器下方；单视频时移到右栏「更多课程」上方 -->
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

        <!-- 更多推荐课程 -->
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

        <!-- 培训评价：一人一课一条，重复提交视为修改 -->
        <section class="bili-panel eval-panel">
          <div class="eval-head">
            <h2 class="eval-head-title">课程评价</h2>
            <span v-if="evaluation.evaluationCount" class="eval-head-score">
              {{ evaluation.averageRating }}<i>分</i>
            </span>
            <span class="eval-head-count">{{ evaluation.evaluationCount }} 条</span>
            <div class="eval-tabs" role="tablist" aria-label="评价排序">
              <button
                v-for="tab in EVAL_SORTS"
                :key="tab.key"
                type="button"
                role="tab"
                class="eval-tab"
                :class="{ 'eval-tab--on': evalSort === tab.key }"
                :aria-selected="evalSort === tab.key"
                @click="evalSort = tab.key"
              >{{ tab.label }}</button>
            </div>
          </div>

          <!-- 发表入口：头像 + 灰底输入条，展开后是完整表单 -->
          <div class="eval-editor" :class="{ 'eval-editor--open': evalOpen }">
            <span class="eval-avatar eval-avatar--me">{{ initialOf(user && user.name) }}</span>
            <button v-if="!evalOpen" type="button" class="eval-editor-box" @click="openEvaluation">
              {{ evaluation.myRating ? '修改我发表过的评价' : '发一条友善的评价吧' }}
            </button>

            <form v-else class="eval-form" @submit.prevent="submitEvaluation">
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
                <span class="eval-rating-text">{{ evalRatingText }}</span>
              </div>

              <label class="eval-label" for="eval-content">评价内容</label>
              <textarea
                id="eval-content"
                v-model="evalForm.content"
                class="eval-textarea"
                rows="3"
                maxlength="500"
                placeholder="说说课程内容和培训效果，至少 2 个字"
              ></textarea>
              <label class="eval-label" for="eval-suggestion">意见与建议（选填）</label>
              <textarea
                id="eval-suggestion"
                v-model="evalForm.suggestion"
                class="eval-textarea"
                rows="2"
                maxlength="500"
                placeholder="选填：意见与建议"
              ></textarea>

              <p v-if="evalError" class="eval-error">{{ evalError }}</p>

              <div class="eval-actions">
                <span class="eval-actions-hint">友善的交流更容易被采纳</span>
                <button type="button" class="eval-btn eval-btn--ghost" @click="closeEvaluation">取消</button>
                <button type="submit" class="eval-btn eval-btn--primary" :disabled="evalSubmitting">
                  {{ evalSubmitting ? '提交中...' : (evaluation.myRating ? '保存修改' : '发布') }}
                </button>
              </div>
            </form>
          </div>

          <ul v-if="commentItems.length" class="eval-comments">
            <li v-for="item in commentItems" :key="item.id" class="eval-comment">
              <span class="eval-avatar">{{ initialOf(item.mine ? (user && user.name) : item.userName) }}</span>
              <div class="eval-comment-body">
                <div class="eval-comment-top">
                  <span class="eval-comment-name">{{ item.mine ? (user && user.name) || '我' : item.userName }}</span>
                  <span v-if="item.mine" class="eval-comment-badge">我的</span>
                  <span class="eval-stars" aria-hidden="true">
                    <span
                      v-for="n in 5"
                      :key="n"
                      class="eval-star"
                      :class="{ 'eval-star--on': n <= item.rating }"
                    >★</span>
                  </span>
                  <button
                    v-if="item.mine"
                    type="button"
                    class="eval-comment-edit"
                    @click="openEvaluation"
                  >修改</button>
                </div>
                <p
                  class="eval-comment-text"
                  :class="{ 'eval-comment-text--clamp': !isExpanded(item.id) }"
                >{{ item.content }}</p>
                <button
                  v-if="isLong(item.content)"
                  type="button"
                  class="eval-comment-toggle"
                  @click="toggleExpand(item.id)"
                >{{ isExpanded(item.id) ? '收起' : '展开' }}</button>
                <p v-if="item.suggestion" class="eval-comment-suggestion">建议：{{ item.suggestion }}</p>
                <div class="eval-comment-foot">
                  <span class="eval-comment-time">{{ formatEvalTime(item.createdAt) }}</span>
                </div>
              </div>
            </li>
          </ul>
          <p v-else class="eval-empty">还没有人评价这门课，学完欢迎说说感受。</p>

          <div v-if="otherCount > PREVIEW_COUNT" class="eval-foot">
            <button type="button" class="eval-btn eval-btn--ghost eval-btn--all" @click="openAllEvaluations">
              查看全部 {{ otherCount }} 条评价
            </button>
          </div>
        </section>
      </aside>
    </div>


    <Teleport to="body">
      <div
        v-if="allOpen"
        class="eval-modal"
      role="dialog"
      aria-modal="true"
      aria-label="全部课程评价"
      @click.self="closeAllEvaluations"
    >
      <div class="eval-modal-card">
        <div class="eval-modal-head">
          <h3 class="eval-modal-title">全部评价</h3>
          <span class="eval-modal-sub">
            {{ evaluation.averageRating }} 分 · 同学评价 {{ otherCount }} 条
          </span>
          <button type="button" class="eval-modal-close" aria-label="关闭" @click="closeAllEvaluations">×</button>
        </div>
        <ul class="eval-modal-list">
          <li v-for="item in allPageItems" :key="item.id" class="eval-comment eval-comment--modal">
            <span class="eval-avatar">{{ initialOf(item.userName) }}</span>
            <div class="eval-comment-body">
              <div class="eval-comment-top">
                <span class="eval-comment-name">{{ item.userName }}</span>
                  <span class="eval-stars" aria-hidden="true">
                    <span
                      v-for="n in 5"
                      :key="n"
                      class="eval-star"
                      :class="{ 'eval-star--on': n <= item.rating }"
                    >★</span>
                  </span>
                <span class="eval-comment-time">{{ formatEvalTime(item.createdAt) }}</span>
              </div>
              <p class="eval-comment-text eval-comment-text--full">{{ item.content }}</p>
              <p v-if="item.suggestion" class="eval-comment-suggestion">建议：{{ item.suggestion }}</p>
            </div>
          </li>
        </ul>
        <div class="eval-modal-foot">
          <span class="eval-modal-count">第 {{ allPage }} / {{ allTotalPages }} 页</span>
          <div class="eval-modal-actions">
            <button
              type="button"
              class="eval-btn eval-btn--ghost"
              :disabled="allPage <= 1"
              @click="allPage -= 1"
            >上一页</button>
            <button
              type="button"
              class="eval-btn eval-btn--ghost"
              :disabled="allPage >= allTotalPages"
              @click="allPage += 1"
            >下一页</button>
          </div>
        </div>
      </div>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { ArrowLeft, FileText } from 'lucide-vue-next';
import { learnerStore } from '../learnerStore.js';
import {
  fetchCourse,
  fetchCourseEvaluations,
  heartbeatStudySession,
  saveLessonProgress,
  startStudySession as startStudySessionApi,
  stopStudySession as stopStudySessionApi,
  submitCourseEvaluation,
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
  averageRating: 0,
  canEvaluate: false,
  myRating: 0,
  myContent: '',
  mySuggestion: '',
  myUpdatedAt: '',
  list: [],
};
const evaluation = ref({ ...EMPTY_EVALUATION });
const evalOpen = ref(false);
const evalSubmitting = ref(false);
const evalError = ref('');
const evalForm = ref({ rating: 5, content: '', suggestion: '' });
const EVAL_RATING_TEXT = ['', '很差', '一般', '还行', '满意', '非常满意'];
const evalRatingText = computed(() => EVAL_RATING_TEXT[evalForm.value.rating] || '');

/* 面板里只放最新 3 条，其余进「查看全部」弹窗，避免人多了无限堆叠 */
const PREVIEW_COUNT = 3;
const ALL_PAGE_SIZE = 5;
const EVAL_SORTS = [{ key: 'latest', label: '最新' }, { key: 'rating', label: '高分' }];
const evalSort = ref('latest');
const allOpen = ref(false);
const allPage = ref(1);
const expandedIds = ref([]);
const currentUserId = computed(() => Number(props.user?.id || 0));
const evalTimeValue = (item) => {
  const stamp = new Date(String(item?.createdAt || '').replace(' ', 'T')).getTime();
  return Number.isNaN(stamp) ? 0 : stamp;
};
const others = computed(() => (evaluation.value.list || [])
  .filter((item) => Number(item.userId || 0) !== currentUserId.value));
const otherCount = computed(() => others.value.length);
const otherEvaluations = computed(() => {
  const rows = others.value.slice();
  if (evalSort.value === 'rating') {
    return rows.sort((a, b) => (Number(b.rating) - Number(a.rating)) || (evalTimeValue(b) - evalTimeValue(a)));
  }
  return rows.sort((a, b) => evalTimeValue(b) - evalTimeValue(a));
});
const myEvaluationItem = computed(() => (evaluation.value.myRating ? {
  id: 'mine',
  mine: true,
  rating: evaluation.value.myRating,
  content: evaluation.value.myContent,
  suggestion: evaluation.value.mySuggestion,
  createdAt: evaluation.value.myUpdatedAt,
} : null));
const commentItems = computed(() => {
  const preview = otherEvaluations.value.slice(0, PREVIEW_COUNT);
  return myEvaluationItem.value ? [myEvaluationItem.value, ...preview] : preview;
});
const allTotalPages = computed(() => Math.max(1, Math.ceil(otherEvaluations.value.length / ALL_PAGE_SIZE)));
const allPageItems = computed(() => {
  const start = (allPage.value - 1) * ALL_PAGE_SIZE;
  return otherEvaluations.value.slice(start, start + ALL_PAGE_SIZE);
});
const initialOf = (name) => {
  const text = String(name || '').replace(/\*/g, '').trim();
  return text ? text.slice(0, 1) : '学';
};
const isLong = (text) => String(text || '').length > 60;
const isExpanded = (id) => expandedIds.value.includes(id);
const toggleExpand = (id) => {
  expandedIds.value = isExpanded(id)
    ? expandedIds.value.filter((item) => item !== id)
    : [...expandedIds.value, id];
};
const openAllEvaluations = () => {
  allPage.value = 1;
  allOpen.value = true;
};
const closeAllEvaluations = () => {
  allOpen.value = false;
};

/* 相对时间，跟评论区一致：今天 / 昨天 / N 天前 / 月-日 */
const formatEvalTime = (value) => {
  if (!value) return '';
  const text = String(value).replace('T', ' ');
  const date = new Date(text.replace(' ', 'T'));
  if (Number.isNaN(date.getTime())) return text.slice(0, 10);
  const now = new Date();
  const dayStart = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
  const days = Math.round((dayStart(now) - dayStart(date)) / 86400000);
  const hhmm = `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
  if (days <= 0) return `今天 ${hhmm}`;
  if (days === 1) return `昨天 ${hhmm}`;
  if (days < 7) return `${days} 天前`;
  if (date.getFullYear() === now.getFullYear()) return `${date.getMonth() + 1}-${date.getDate()}`;
  return text.slice(0, 10);
};

const loadEvaluation = async (courseId) => {
  evaluation.value = { ...EMPTY_EVALUATION };
  expandedIds.value = [];
  allPage.value = 1;
  if (!courseId) return;
  try {
    const data = await fetchCourseEvaluations(courseId);
    evaluation.value = {
      ...EMPTY_EVALUATION,
      ...data,
      myRating: Number(data?.myRating || 0),
      evaluationCount: Number(data?.evaluationCount || 0),
      averageRating: Number(data?.averageRating || 0),
      list: data?.list || [],
    };
  } catch {
    // 评价加载失败只是少一块内容，不影响看视频
  }
};

const openEvaluation = () => {
  evalOpen.value = true;
  evalError.value = '';
  evalForm.value = {
    rating: evaluation.value.myRating || 5,
    content: evaluation.value.myContent || '',
    suggestion: evaluation.value.mySuggestion || '',
  };
};

const closeEvaluation = () => {
  evalOpen.value = false;
  evalError.value = '';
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
      suggestion: String(evalForm.value.suggestion || '').trim(),
    });
    evalOpen.value = false;
    showToast(isUpdate ? '评价已更新，感谢反馈。' : '评价已提交，感谢反馈。', 'success');
    await loadEvaluation(props.courseId);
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

const markCourseAsStudying = () => {
  const cachedCourse = learnerStore.courses.find((item) => item.id === props.courseId);
  if (!cachedCourse) return;
  cachedCourse.status = 'studying';
  cachedCourse.statusLabel = '学习中';
  cachedCourse.lastStudiedAt = new Date().toISOString();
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
    });
  }
  // 优先用更新时间排序（精确）；旧接口没有时间字段时退化为按观看秒数近似
  const useTimestamp = watchedLessons.some((item) => item.stamp > 0);
  let latest = null;
  for (const item of watchedLessons) {
    const rank = useTimestamp ? item.stamp : item.watched;
    // 排序键相同（如批量导入的时间戳一致）时，优先未完成的课时
    const better = !latest || rank > latest.rank
      || (rank === latest.rank && latest.completed && !item.completed);
    if (better) latest = { ...item, rank };
  }
  if (latest) {
    if (!latest.completed) return { ci: 0, li: latest.li };
    // 刚看完最后一节，顺延到下一节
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
    evalOpen.value = false;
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

// 相关课程推荐（排除当前课程，随机取 2 门）
const relatedCourses = computed(() => {
  const list = learnerStore.courses.filter(c => c.published && c.id !== props.courseId);
  // Fisher-Yates 洗牌后取前 2，保证每次进入都可能是不同课程
  const shuffled = [...list];
  for (let i = shuffled.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1));
    [shuffled[i], shuffled[j]] = [shuffled[j], shuffled[i]];
  }
  return shuffled.slice(0, 2).map(c => ({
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

// 断点续学：视频元数据加载完成后，跳到上次观看位置（未看完且位置有效时）。
const handleVideoLoaded = (event) => {
  const video = event.target;
  const lesson = currentLesson.value;
  if (!video || !lesson || !isActiveVideoEvent(event)) return;
  const watched = Math.floor(Number(lesson.watchedSeconds || 0));
  const duration = Number(video.duration || lesson.durationSeconds || 0);
  // 看到接近结尾（留 5 秒容差）视为已看完，不回退
  if (lesson.completed || watched <= 0 || !Number.isFinite(duration) || duration <= 0) return;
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
  if (Date.now() - lastProgressSavedAt >= 15000) {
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
  if (cursorIdleTimer) {
    window.clearTimeout(cursorIdleTimer);
    cursorIdleTimer = null;
  }
  void stopStudySession();
  if (elapsedSeconds.value > 0 && currentLesson.value && !currentLesson.value.completed) {
    saveCurrentProgress(false, elapsedSeconds.value);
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
  .col-side { position: sticky; top: 16px; align-self: start; }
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

/* ------------------------------------------------- 培训评价（哔哩哔哩式评论区） */
.eval-panel { padding-bottom: 8px; }

.eval-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px 10px;
  border-bottom: 1px solid var(--app-border-soft);
}
.eval-head-title { margin: 0; font-size: 14px; font-weight: 700; color: var(--app-heading); }
.eval-head-score { font-size: 14px; font-weight: 700; color: #f5a623; }
.eval-head-score i { margin-left: 1px; font-size: 10px; font-style: normal; font-weight: 600; }
.eval-head-count { font-size: 12px; color: var(--app-text-4); }
.eval-tabs { display: flex; gap: 10px; margin-left: auto; }
.eval-tab {
  border: none;
  background: none;
  padding: 0;
  font-size: 12px;
  color: var(--app-text-4);
  cursor: pointer;
  transition: color 0.15s ease;
}
.eval-tab:hover { color: var(--app-text-2); }
.eval-tab--on { color: var(--app-accent-deep); font-weight: 700; }

/* 头像 */
.eval-avatar {
  flex: 0 0 auto;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--app-accent-deep);
  background: var(--app-accent-soft);
  user-select: none;
}
.eval-avatar--me { color: #ffffff; background: #0f5d78; }

/* 发表入口 */
.eval-editor { display: flex; align-items: flex-start; gap: 9px; padding: 12px 16px; }
.eval-editor--open { flex-direction: column; }
.eval-editor--open > .eval-avatar { display: none; }
.eval-editor-box {
  flex: 1 1 auto;
  height: 34px;
  padding: 0 12px;
  text-align: left;
  border: 1px solid var(--app-border-soft);
  border-radius: 8px;
  background: var(--app-surface-2);
  color: var(--app-text-4);
  font: inherit;
  font-size: 12.5px;
  cursor: text;
  transition: border-color 0.15s ease, background 0.15s ease;
}
.eval-editor-box:hover { border-color: var(--app-accent-border); color: var(--app-text-3); }

.eval-form { display: flex; flex-direction: column; gap: 7px; width: 100%; }
.eval-rating { display: flex; align-items: center; gap: 3px; }
.eval-star-btn {
  border: none;
  background: none;
  padding: 0 1px;
  font-size: 19px;
  line-height: 1;
  color: var(--app-border);
  cursor: pointer;
  transition: color 0.15s ease, transform 0.15s ease;
}
.eval-star-btn:hover { transform: translateY(-1px); }
.eval-star-btn--on { color: #f5a623; }
.eval-rating-text { margin-left: 6px; font-size: 12px; font-weight: 600; color: var(--app-text-4); }
.eval-label { margin-top: 2px; font-size: 11.5px; font-weight: 600; color: var(--app-text-4); }
.eval-textarea {
  width: 100%;
  box-sizing: border-box;
  padding: 9px 10px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
  background: var(--app-surface);
  color: var(--app-text);
  font: inherit;
  font-size: 12.5px;
  line-height: 1.6;
  resize: vertical;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.eval-textarea:focus {
  outline: none;
  border-color: var(--app-accent);
  box-shadow: 0 0 0 3px var(--app-accent-soft);
}
.eval-error { margin: 0; font-size: 12px; color: var(--app-red-600); }
.eval-actions { display: flex; align-items: center; gap: 8px; }
.eval-actions-hint { margin-right: auto; font-size: 11px; color: var(--app-text-5); }

.eval-btn {
  height: 32px;
  padding: 0 14px;
  border-radius: 8px;
  border: 1px solid transparent;
  font: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}
/* 主按钮固定深青底 + 白字：不依赖可变的 accent 令牌，任何主题下都看得清 */
.eval-btn--primary { background: #0f5d78; color: #ffffff; }
.eval-btn--primary:hover { background: #0b4a60; color: #ffffff; }
.eval-btn--primary:focus-visible { outline: 2px solid #0f5d78; outline-offset: 2px; }
.eval-btn--primary:disabled { opacity: 0.6; cursor: default; }
.eval-btn--ghost { background: var(--app-surface); border-color: var(--app-border); color: var(--app-text-3); }
.eval-btn--ghost:hover:not(:disabled) { border-color: var(--app-accent-border); color: var(--app-accent-deep); }
.eval-btn--ghost:disabled { opacity: 0.45; cursor: default; }

/* 评论列表 */
.eval-comments { list-style: none; margin: 0; padding: 0 16px; }
.eval-comment {
  display: flex;
  gap: 9px;
  padding: 12px 0;
  border-top: 1px solid var(--app-border-soft);
}
.eval-comment:first-child { border-top: none; padding-top: 10px; }
.eval-comment-body { flex: 1 1 auto; min-width: 0; }
.eval-comment-top { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.eval-comment-name { font-size: 12.5px; font-weight: 700; color: var(--app-accent-deep); }
.eval-comment-badge {
  padding: 1px 4px;
  border-radius: 3px;
  font-size: 10px;
  font-weight: 700;
  color: #ffffff;
  background: #0f5d78;
}
.eval-comment-edit {
  margin-left: auto;
  border: none;
  background: none;
  padding: 0;
  font-size: 11.5px;
  color: var(--app-text-4);
  cursor: pointer;
}
.eval-comment-edit:hover { color: var(--app-accent-deep); }
.eval-stars { display: inline-flex; gap: 1px; line-height: 1; }
.eval-star { font-size: 11px; color: var(--app-border); }
.eval-star--on { color: #f5a623; }
.eval-comment-text {
  margin: 5px 0 0;
  font-size: 13px;
  line-height: 1.72;
  color: var(--app-text);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
.eval-comment-text--clamp {
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.eval-comment-text--full { white-space: pre-wrap; }
.eval-comment-toggle {
  margin-top: 2px;
  border: none;
  background: none;
  padding: 0;
  font: inherit;
  font-size: 12px;
  color: var(--app-accent-deep);
  cursor: pointer;
}
.eval-comment-suggestion {
  margin: 5px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--app-text-4);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
.eval-comment-foot { margin-top: 6px; }
.eval-comment-time { font-size: 11px; color: var(--app-text-5); }
.eval-empty { margin: 0; padding: 14px 16px 18px; font-size: 12.5px; color: var(--app-text-4); }
.eval-foot { padding: 2px 16px 12px; }
.eval-btn--all { width: 100%; }

/* 全部评价弹窗 */
.eval-modal {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(12, 26, 38, 0.45);
  backdrop-filter: blur(2px);
}
.eval-modal-card {
  width: 100%;
  max-width: 640px;
  max-height: min(80vh, 760px);
  display: flex;
  flex-direction: column;
  background: var(--app-surface);
  border-radius: 14px;
  box-shadow: 0 24px 48px rgba(15, 30, 51, 0.28);
  overflow: hidden;
}
.eval-modal-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--app-border-soft);
}
.eval-modal-title { margin: 0; font-size: 15px; font-weight: 700; color: var(--app-heading); }
.eval-modal-sub { font-size: 12px; color: var(--app-text-4); }
.eval-modal-close {
  margin-left: auto;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--app-text-3);
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
}
.eval-modal-close:hover { background: var(--app-surface-2); color: var(--app-heading); }
.eval-modal-list { list-style: none; margin: 0; padding: 0 20px; overflow-y: auto; flex: 1 1 auto; }
.eval-comment--modal { padding: 14px 0; }
.eval-comment--modal .eval-avatar { width: 34px; height: 34px; font-size: 13.5px; }
.eval-comment--modal .eval-comment-text { font-size: 13.5px; }
.eval-comment--modal .eval-comment-time { margin-left: auto; }
.eval-modal-foot {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 20px;
  border-top: 1px solid var(--app-border-soft);
}
.eval-modal-count { font-size: 12px; color: var(--app-text-4); }
.eval-modal-actions { display: flex; gap: 8px; margin-left: auto; }

@media (max-width: 640px) {
  .top-bar { padding: 14px; gap: 10px; }
  .eyebrow-lesson { display: none; }
  .chip { display: none; }
  .card { padding: 16px; }
}
</style>
