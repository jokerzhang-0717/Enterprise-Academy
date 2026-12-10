<template>
  <div class="messages-page">
    <div class="messages-page-head">
      <div v-if="!detailMode">
        <div class="msg-head-row">
          <h1 class="msg-head-title">消息中心</h1>
          <span class="msg-head-tag">实时推送已开启</span>
        </div>
        <p class="msg-head-hint">
          汇集全企培训公告与通知，与管理员在「公告管理」中发布的已发布公告实时同步
        </p>
      </div>

      <div v-if="!detailMode" class="msg-head-actions">
        <button
          v-if="selectedIds.length"
          @click="handleMarkSelectedRead"
          class="msg-head-btn"
        >
          <MailOpen class="msg-head-icon" />
          <span>标记已读 (<span v-count-up="selectedIds.length"></span>)</span>
        </button>
        <button
          @click="handleMarkAllRead"
          class="msg-head-btn"
        >
          <CheckCheck class="msg-head-icon" />
          <span>全部已读</span>
        </button>
      </div>
    </div>

    <Teleport to="body">
      <Transition name="toast">
        <div
          v-if="deleteNotice"
          role="status"
          style="position: fixed; top: 88px; left: 0; right: 0; margin: 0 auto; z-index: 70"
          class="msg-toast"
        >
          <span class="msg-toast-icon">
            <CheckCheck class="msg-toast-svg" />
          </span>
          <div class="msg-toast-body">
            <p class="msg-toast-text">{{ deleteNotice }}</p>
          </div>
          <button
            aria-label="关闭提示"
            @click="clearDeleteNotice"
            class="toast-close"
          >
            <X class="msg-toast-svg" />
          </button>
        </div>
      </Transition>
    </Teleport>

    <div v-if="detailMode && selectedMessage" class="messages-detail">
      <button
        type="button"
        class="back-link"
        @click="goBackToList"
      >
        <ChevronLeft class="back-link-icon" />
        <span>返回消息列表</span>
      </button>

      <article class="msg-detail">
        <div class="msg-detail-head">
          <div class="msg-detail-meta">
            <span class="msg-detail-type">{{ selectedMessage.typeLabel }}</span>
            <span class="msg-detail-sender">{{ selectedMessage.sender }}</span>
            <span class="msg-detail-time">{{ selectedMessage.time }}</span>
          </div>
          <h2 class="msg-detail-title">{{ selectedMessage.title }}</h2>
        </div>

        <div class="msg-detail-body">
          <div class="msg-detail-content">
            {{ selectedMessage.details?.fullContent || selectedMessage.preview }}
          </div>

          <section v-if="selectedMessage.details?.bulletPoints?.length" class="msg-detail-note">
            <h3 class="msg-detail-note-title">注意事项</h3>
            <ul class="msg-detail-note-list">
              <li v-for="(point, index) in selectedMessage.details.bulletPoints" :key="index" class="msg-detail-note-item">
                <span class="msg-detail-dot" />
                <span>{{ point }}</span>
              </li>
            </ul>
          </section>

          <section v-if="selectedMessage.details?.attachments?.length" class="msg-detail-attach">
            <h3 class="msg-detail-note-title">附件（{{ selectedMessage.details.attachments.length }}）</h3>
            <div class="msg-detail-attach-grid">
              <div v-for="attachment in selectedMessage.details.attachments" :key="attachment.name" class="msg-detail-attach-item">
                <span class="msg-detail-attach-icon"><FileText class="msg-detail-attach-svg" /></span>
                <div class="msg-detail-attach-body">
                  <p class="msg-detail-attach-name">{{ attachment.name }}</p>
                  <p class="msg-detail-attach-meta">{{ attachment.size }}<span v-if="attachment.source"> · {{ attachment.source }}</span></p>
                </div>
              </div>
            </div>
          </section>

          <section v-if="selectedMessage.details?.officialNoticeId || selectedMessage.details?.examDuration || selectedMessage.details?.passingScore" class="msg-detail-facts">
            <div v-if="selectedMessage.details.officialNoticeId" class="msg-detail-fact">
              <p class="msg-detail-fact-label">通知编号</p>
              <p class="msg-detail-fact-value">{{ selectedMessage.details.officialNoticeId }}</p>
            </div>
            <div v-if="selectedMessage.details.examDuration" class="msg-detail-fact">
              <p class="msg-detail-fact-label">考试时长</p>
              <p class="msg-detail-fact-value">{{ selectedMessage.details.examDuration }}</p>
            </div>
            <div v-if="selectedMessage.details.passingScore" class="msg-detail-fact">
              <p class="msg-detail-fact-label">合格标准</p>
              <p class="msg-detail-fact-value">{{ selectedMessage.details.passingScore }}</p>
            </div>
          </section>
        </div>
      </article>
    </div>
    <div v-else-if="detailMode" class="msg-detail-empty">
      未找到这条消息，请返回消息列表重新选择。
    </div>

    <div v-else class="messages-list-page">
      <div class="messages-list-column">
        <div class="msg-list-bar">
          <label class="msg-list-bar-select">
            <input
              type="checkbox"
              :checked="paginatedMessages.length > 0 && paginatedMessages.every(message => selectedIds.includes(message.id))"
              @change="toggleSelectAll"
              class="msg-check"
            />
            <span>全选</span>
          </label>
          <span>共 {{ messages.length }} 条公告，{{ unreadCount }} 条未读</span>
        </div>

        <div ref="cardsEl" class="messages-cards">
          <div
            v-for="msg in paginatedMessages"
            :key="msg.id"
            :id="`message-${msg.id}`"
            :class="[{ 'search-result-target': searchTargetId === `message-${msg.id}` }, 'msg-card']"
            @click="emit('open-message', msg.id)"
          >
            <div class="msg-card-row">
              <input
                type="checkbox"
                :checked="selectedIds.includes(msg.id)"
                @click.stop="toggleSelect(msg.id)"
                class="msg-check"
              />

              <div class="msg-card-main">
                <div class="msg-card-meta">
                  <div class="msg-card-meta-left">
                    <span class="msg-card-type">{{ msg.typeLabel }}</span>
                    <span v-if="!msg.isRead" class="msg-card-unread">未读</span>
                    <span class="msg-card-sender">{{ msg.sender }}</span>
                  </div>
                  <span class="msg-card-time">{{ msg.time }}</span>
                </div>

                <h3 class="msg-card-title">{{ msg.title }}</h3>

                <p class="msg-card-preview">{{ msg.preview }}</p>
              </div>

              <span class="msg-card-more">
                <span>查看详情</span>
                <ChevronRight class="msg-card-more-icon" />
              </span>
            </div>
          </div>
          <div v-if="!messages.length" class="msg-list-empty">暂无公告</div>
        </div>

        <div v-if="messages.length" class="messages-pagination">
          <span>显示 {{ displayedRange.start }} - {{ displayedRange.end }} 条，共 {{ messages.length }} 条</span>
          <div v-if="totalPages > 1" class="msg-pager">
            <button
              type="button"
              :disabled="currentPage === 1"
              @click="currentPage--"
              class="msg-pager-nav"
              aria-label="上一页"
            >
              <ChevronLeft class="msg-pager-icon" />
            </button>
            <button
              v-for="page in totalPages"
              :key="page"
              type="button"
              @click="currentPage = page"
              :aria-current="currentPage === page ? 'page' : undefined"
              class="msg-pager-page"
              :class="{ 'msg-pager-page-active': currentPage === page }"
            >
              {{ page }}
            </button>
            <button
              type="button"
              :disabled="currentPage === totalPages"
              @click="currentPage++"
              class="msg-pager-nav"
              aria-label="下一页"
            >
              <ChevronRight class="msg-pager-icon" />
            </button>
          </div>
        </div>
      </div>

    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import {
  CheckCheck,
  FileText,
  ChevronRight,
  ChevronLeft,
  MailOpen,
  X
} from 'lucide-vue-next';
import { useMessages, markAllMessagesRead, markMessageRead, loadMessages } from '../composables/useMessages.js';

const props = defineProps({
  detailMode: {
    type: Boolean,
    default: false,
  },
  selectedMessageId: {
    type: String,
    default: 'msg-1',
  },
  searchTargetId: {
    type: String,
    default: '',
  },
});

const emit = defineEmits(['navigate', 'open-message']);

const messages = useMessages();
const currentPage = ref(1);
const isFullscreen = ref(false);
const cardsEl = ref(null);
const fitCount = ref(0);
let cardsObserver;
let measureFrame = 0;
// 每页条数按可用高度算，铺满不留空白
const pageSize = computed(() => fitCount.value || (isFullscreen.value ? 5 : 4));
const selectedIds = ref([]);
const selectedMessage = computed(() => messages.value.find(message => message.id === props.selectedMessageId));
const unreadCount = computed(() => messages.value.filter(message => !message.isRead).length);
const totalPages = computed(() => Math.ceil(messages.value.length / pageSize.value));
const paginatedMessages = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value;
  return messages.value.slice(start, start + pageSize.value);
});
const displayedRange = computed(() => ({
  start: messages.value.length ? (currentPage.value - 1) * pageSize.value + 1 : 0,
  end: Math.min(currentPage.value * pageSize.value, messages.value.length),
}));
const deleteNotice = ref('');
let deleteNoticeTimeout;

const syncFullscreen = () => {
  isFullscreen.value = Boolean(document.fullscreenElement);
};

const CARD_GAP = 12;

const measureFit = () => {
  const el = cardsEl.value;
  if (!el || props.detailMode || !messages.value.length) return;
  const card = el.querySelector('.msg-card');
  const cardHeight = card ? card.offsetHeight : 0;
  const available = el.clientHeight;
  if (!cardHeight || available < 60) return;
// 一页至少 4 条，放得下就多放一条，免得底部留一整块空白
  const count = Math.max(4, Math.floor((available + CARD_GAP) / (cardHeight + CARD_GAP)));
  fitCount.value = Math.min(count, messages.value.length);
};

const scheduleMeasure = () => {
  if (measureFrame) return;
  measureFrame = requestAnimationFrame(() => {
    measureFrame = 0;
    measureFit();
  });
};

onMounted(() => {
  syncFullscreen();
  document.addEventListener('fullscreenchange', syncFullscreen);
  window.addEventListener('resize', scheduleMeasure);

  loadMessages(true)
    .catch(() => {})
    .finally(() => {
      nextTick(() => {
        if (cardsEl.value && !cardsObserver) {
          cardsObserver = new ResizeObserver(scheduleMeasure);
          cardsObserver.observe(cardsEl.value);
        }
        scheduleMeasure();
      });
    });
});

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', syncFullscreen);
  window.removeEventListener('resize', scheduleMeasure);
  if (cardsObserver) {
    cardsObserver.disconnect();
    cardsObserver = null;
  }
  if (measureFrame) {
    cancelAnimationFrame(measureFrame);
    measureFrame = 0;
  }
});

watch(messages, () => nextTick(scheduleMeasure));

watch(totalPages, pageCount => {
  if (currentPage.value > pageCount) currentPage.value = Math.max(pageCount, 1);
});

watch(
  [() => props.searchTargetId, messages],
  ([targetId, records]) => {
    if (!targetId) return;
    const messageIndex = records.findIndex(message => `message-${message.id}` === targetId);
    if (messageIndex < 0) return;
    currentPage.value = Math.floor(messageIndex / pageSize.value) + 1;
    nextTick(() => document.getElementById(targetId)?.scrollIntoView({ behavior: 'smooth', block: 'center' }));
  },
  { immediate: true, deep: true },
);

const goBackToList = () => {
  emit('navigate', 'messages');
};

const handleMarkAllRead = async () => {
  const unreadBeforeUpdate = unreadCount.value;
  if (!unreadBeforeUpdate) {
    showNotice('所有消息已是已读状态');
    return;
  }
  try {
    await markAllMessagesRead();
    showNotice(`已将 ${unreadBeforeUpdate} 条未读消息标记为已读`);
  } catch {
    showNotice('标记已读失败，请稍后重试');
  }
};

// 学员端不能删公告，这里做成真正落地的标记已读
const handleMarkSelectedRead = async () => {
  if (!selectedIds.value.length) return;
  const targets = messages.value.filter(
    message => selectedIds.value.includes(message.id) && !message.isRead,
  );
  if (!targets.length) {
    selectedIds.value = [];
    showNotice('所选公告已是已读状态');
    return;
  }
  try {
    for (const message of targets) {
      await markMessageRead(message.id, true);
    }
    showNotice(`已将 ${targets.length} 条公告标记为已读`);
  } catch (error) {
    showNotice(error?.message || '标记已读失败，请稍后重试');
  } finally {
    selectedIds.value = [];
  }
};

const clearDeleteNotice = () => {
  clearTimeout(deleteNoticeTimeout);
  deleteNotice.value = '';
};

const showNotice = (message) => {
  deleteNotice.value = message;
  clearTimeout(deleteNoticeTimeout);
  deleteNoticeTimeout = setTimeout(clearDeleteNotice, 4000);
};

const toggleSelect = (id) => {
  if (selectedIds.value.includes(id)) {
    selectedIds.value = selectedIds.value.filter(i => i !== id);
  } else {
    selectedIds.value.push(id);
  }
};

const toggleSelectAll = () => {
  const currentPageIds = paginatedMessages.value.map(message => message.id);
  const allCurrentPageSelected = currentPageIds.every(id => selectedIds.value.includes(id));
  if (allCurrentPageSelected) {
    selectedIds.value = selectedIds.value.filter(id => !currentPageIds.includes(id));
  } else {
    selectedIds.value = [...new Set([...selectedIds.value, ...currentPageIds])];
  }
};
</script>

<style scoped>
/* 显式声明关闭按钮样式，避掉浏览器默认灰框 */
.toast-close {
  display: grid;
  place-items: center;
  flex: none;
  width: 28px;
  height: 28px;
  padding: 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--app-text-5, #94a3b8);
  cursor: pointer;
  transition: background-color .15s ease, color .15s ease;
}
.toast-close:hover {
  background: var(--app-surface-3, #e8eff7);
  color: var(--app-text-3, #48566b);
}

/* 消息中心铺满视口，内部滚动 */
.messages-page {
  --msg-bleed: clamp(12px, 2vw, 32px);
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
  margin: calc(-1 * var(--msg-bleed));
  padding: 20px var(--msg-bleed) 10px;
  max-height: calc(100dvh - 64px);
  animation: enter-in .2s ease both;
}

@keyframes enter-in {
  from { opacity: 0; }
  to { opacity: 1; }
}

.messages-page-head {
  display: flex;
  flex: none;
  flex-direction: column;
  justify-content: space-between;
  gap: 16px;
}

.msg-head-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.msg-head-title {
  margin: 0;
  font-size: 24px;
  line-height: 32px;
  font-weight: 800;
  letter-spacing: -.025em;
  color: var(--app-text);
}

.msg-head-tag {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--app-accent-soft);
  color: var(--app-text);
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
}

.msg-head-hint {
  margin: 2px 0 0;
  font-size: 12px;
  line-height: 16px;
  color: var(--app-text-4);
}

.msg-head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.msg-head-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  border: 1px solid var(--app-accent-border);
  border-radius: 12px;
  background: var(--app-surface);
  color: var(--app-text);
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color .15s cubic-bezier(.4, 0, .2, 1);
}

.msg-head-btn:hover {
  background: var(--app-accent-soft);
}

.msg-head-icon {
  width: 14px;
  height: 14px;
}

@media (min-width: 768px) {
  .messages-page-head {
    flex-direction: row;
    align-items: center;
  }
}

.msg-toast {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  width: min(90vw, 380px);
  padding: 14px 16px;
  border-radius: 12px;
  background: var(--app-surface);
  box-shadow: 0 10px 15px -3px rgba(15, 23, 42, .1), 0 4px 6px -4px rgba(15, 23, 42, .1);
}

.msg-toast-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 32px;
  height: 32px;
  border-radius: 999px;
  background: var(--app-emerald-soft);
  color: var(--app-emerald-strong);
}

.msg-toast-svg {
  width: 16px;
  height: 16px;
}

.msg-toast-body {
  min-width: 0;
  flex: 1 1 0%;
}

.msg-toast-text {
  margin: 0;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  color: var(--app-text);
}

.messages-list-page,
.messages-list-column {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  flex-direction: column;
}

.messages-list-column {
  margin-top: 18px;
}

.msg-list-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 4px;
  font-size: 12px;
  line-height: 16px;
  color: var(--app-text-4);
}

.msg-list-bar-select {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}

.msg-check {
  accent-color: var(--app-violet);
}

.messages-cards {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding-right: 2px;
  scrollbar-width: thin;
  scrollbar-color: var(--app-border-strong, #cbd5e1) transparent;
}

.messages-cards .msg-card {
  flex: none;
}

.messages-cards::-webkit-scrollbar {
  width: 8px;
}

.messages-cards::-webkit-scrollbar-thumb {
  background: var(--app-border-strong, #cbd5e1);
  border-radius: 999px;
}

.msg-card {
  position: relative;
  padding: 12px 16px;
  border: 1px solid var(--app-accent-soft);
  border-radius: 12px;
  background: var(--app-surface);
  box-shadow: 0 1px 2px 0 rgba(0, 0, 0, .05);
  cursor: pointer;
  transition: all .15s cubic-bezier(.4, 0, .2, 1);
}

.msg-card:hover {
  border-color: var(--app-accent-border);
  background: var(--app-accent-soft);
}

.msg-card-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.msg-card-main {
  min-width: 0;
  flex: 1 1 0%;
}

.msg-card-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  line-height: 16px;
}

.msg-card-meta-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.msg-card-type {
  font-size: 11px;
  font-weight: 600;
  color: var(--app-text);
}

.msg-card-unread {
  padding: 0 6px;
  border-radius: 4px;
  background: var(--app-red-100);
  color: var(--app-red-600);
  font-size: 10px;
  font-weight: 700;
}

.msg-card-sender {
  font-size: 11px;
  color: var(--app-text-4);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-card-time {
  font-size: 11px;
  color: var(--app-text-5);
}

.msg-card-title {
  margin: 10px 0 0;
  font-size: 14px;
  line-height: 20px;
  font-weight: 700;
  color: var(--app-text);
}

.msg-card-preview {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.375;
  color: var(--app-text-4);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.msg-card-more {
  display: flex;
  align-items: center;
  gap: 2px;
  flex: none;
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  color: var(--app-text);
}

.msg-card-more-icon {
  width: 12px;
  height: 12px;
}

.msg-list-empty {
  padding: 0;
  border: 1px dashed var(--app-border-strong);
  border-radius: 16px;
  background: var(--app-surface);
  text-align: center;
  font-size: 14px;
  line-height: 20px;
  color: var(--app-text-5);
}

.messages-pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex: none;
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px solid var(--app-accent-soft);
  font-size: 12px;
  line-height: 16px;
  color: var(--app-text-4);
}

.msg-pager {
  display: flex;
  align-items: center;
  gap: 4px;
}

.msg-pager-nav {
  padding: 4px;
  border: 1px solid var(--app-border);
  border-radius: 4px;
  background: none;
  color: var(--app-text-3);
  cursor: pointer;
}

.msg-pager-nav:hover:not(:disabled) {
  background: var(--app-surface);
}

.msg-pager-nav:disabled {
  cursor: not-allowed;
  opacity: .4;
}

.msg-pager-page {
  padding: 2px 10px;
  border: 1px solid var(--app-accent-border);
  border-radius: 4px;
  background: var(--app-surface);
  font-size: 12px;
  line-height: 16px;
  color: var(--app-text-4);
  cursor: pointer;
}

.msg-pager-page:hover {
  background: var(--app-accent-soft);
}

.msg-pager-page-active {
  background: var(--app-accent);
  color: var(--app-ink-solid);
  font-weight: 700;
}

.msg-pager-icon {
  width: 14px;
  height: 14px;
}

.messages-detail {
  flex: 1 1 auto;
  min-height: 0;
  margin-top: 12px;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding-right: 2px;
}

.search-result-target {
  border-color: var(--app-accent);
}

.msg-card.search-result-target {
  border-color: var(--app-accent);
  box-shadow: 0 0 0 3px var(--app-accent-soft);
}

.back-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  align-self: flex-start;
  padding: 6px 12px;
  border: 1px solid var(--app-border);
  border-radius: 8px;
  background: var(--app-surface);
  color: var(--app-text-2);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  outline: none;
  transition: border-color 0.15s, color 0.15s;
}

.back-link:hover {
  border-color: var(--app-accent);
  color: var(--app-accent-deep);
}

.back-link:focus,
.back-link:focus-visible {
  outline: none;
  box-shadow: none;
}

.back-link-icon {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
}

.msg-detail {
  overflow: hidden;
  border: 1px solid var(--app-accent-soft);
  border-radius: 16px;
  background: var(--app-surface);
  box-shadow: 0 1px 2px 0 rgba(0, 0, 0, .05);
}

.msg-detail-head {
  padding: 20px 24px;
  border-bottom: 1px solid var(--app-blue-70);
  background-image: linear-gradient(to right, var(--app-blue-25), var(--app-surface));
}

.msg-detail-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  line-height: 16px;
}

.msg-detail-type {
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--app-accent-soft);
  color: var(--app-accent-deep);
  font-weight: 600;
}

.msg-detail-sender {
  color: var(--app-text-4);
}

.msg-detail-time {
  margin-left: auto;
  color: var(--app-text-5);
}

.msg-detail-title {
  margin: 16px 0 0;
  font-size: 20px;
  line-height: 1.625;
  font-weight: 700;
  color: var(--app-text);
}

.msg-detail-body {
  margin-top: 24px;
  padding: 24px;
}

.msg-detail-content {
  white-space: pre-line;
  font-size: 14px;
  line-height: 1.75rem;
  color: var(--app-text-3);
}

.msg-detail-note {
  margin-top: 24px;
  padding: 16px;
  border-radius: 12px;
  background: var(--app-surface-2);
}

.msg-detail-note-title {
  margin: 0 0 12px;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  color: var(--app-text);
}

.msg-detail-note-list {
  margin: 10px 0 0;
  padding: 0;
  list-style: none;
}

.msg-detail-note-item {
  display: flex;
  gap: 10px;
  font-size: 14px;
  line-height: 24px;
  color: var(--app-text-3);
}

.msg-detail-dot {
  flex: none;
  width: 6px;
  height: 6px;
  margin-top: 8px;
  border-radius: 999px;
  background: var(--app-accent-ink-2);
}

.msg-detail-attach,
.msg-detail-facts {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--app-blue-70);
}

.msg-detail-attach-grid {
  display: grid;
  gap: 12px;
}

.msg-detail-attach-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px;
  border: 1px solid var(--app-border);
  border-radius: 12px;
}

.msg-detail-attach-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 8px;
  background: var(--app-blue-50);
  color: var(--app-accent-ink);
}

.msg-detail-attach-svg {
  width: 16px;
  height: 16px;
}

.msg-detail-attach-body {
  min-width: 0;
}

.msg-detail-attach-name {
  margin: 0;
  word-break: break-all;
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  color: var(--app-text-2);
}

.msg-detail-attach-meta {
  margin: 4px 0 0;
  font-size: 11px;
  color: var(--app-text-5);
}

.msg-detail-facts {
  display: grid;
  gap: 12px;
}

.msg-detail-fact {
  padding: 12px;
  border-radius: 8px;
  background: var(--app-surface-2);
}

.msg-detail-fact-label {
  margin: 0;
  font-size: 11px;
  color: var(--app-text-5);
}

.msg-detail-fact-value {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  color: var(--app-text-2);
}

.msg-detail-empty {
  padding: 32px;
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: var(--app-surface);
  text-align: center;
  font-size: 14px;
  line-height: 20px;
  color: var(--app-text-4);
}

@media (min-width: 640px) {
  .msg-detail-head {
    padding-left: 32px;
    padding-right: 32px;
  }
  .msg-detail-body {
    padding-left: 32px;
    padding-right: 32px;
  }
  .msg-detail-attach-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .msg-detail-facts {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

/* 提示条挂 body 上，右下角淡入 */
.toast-enter-active,
.toast-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translateY(8px);
}
</style>