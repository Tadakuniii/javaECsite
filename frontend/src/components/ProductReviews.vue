<script setup lang="ts">
import { onMounted, ref } from 'vue'

const props = defineProps<{ productId: number }>()
const emit = defineEmits<{ posted: [rating: number] }>()
interface Review {
  id: number
  authorName: string
  rating: number
  comment: string
  ownReview: boolean
}

const reviews = ref<Review[]>([])
const rating = ref(5)
const comment = ref('')
const loading = ref(true)
const loaded = ref(false)
const alreadyPosted = ref(false)
const nextBeforeId = ref<number | null>(null)
const saving = ref(false)
const errorMessage = ref('')
const successMessage = ref('')
const endpoint = `/api/products/${props.productId}/reviews`

async function loadReviews(beforeId?: number) {
  loading.value = true
  errorMessage.value = ''
  try {
    const response = await fetch(beforeId === undefined ? endpoint : `${endpoint}?beforeId=${beforeId}`)
    if (!response.ok) throw new Error()
    const page = await response.json() as {
      reviews: Review[]
      nextBeforeId: number | null
      alreadyPosted: boolean
    }
    reviews.value = beforeId === undefined ? page.reviews : [...reviews.value, ...page.reviews]
    nextBeforeId.value = page.nextBeforeId
    alreadyPosted.value = page.alreadyPosted
    loaded.value = true
  } catch {
    errorMessage.value = 'レビューを取得できませんでした'
  } finally {
    loading.value = false
  }
}

async function submitReview() {
  if (saving.value || !comment.value.trim()) return
  saving.value = true
  errorMessage.value = ''
  try {
    const csrfResponse = await fetch('/api/csrf')
    if (!csrfResponse.ok) throw new Error('接続を確認してください')
    const csrf = await csrfResponse.json() as { headerName: string; token: string }
    const response = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
      body: JSON.stringify({ rating: rating.value, comment: comment.value.trim() }),
    })
    if (response.status === 409) {
      await loadReviews()
      if (!errorMessage.value) errorMessage.value = 'この商品には投稿済みです'
      return
    }
    if (!response.ok) throw new Error('レビューを投稿できませんでした')
    const posted = await response.json() as Review
    reviews.value.unshift(posted)
    emit('posted', posted.rating)
    alreadyPosted.value = true
    comment.value = ''
    successMessage.value = 'レビューを投稿しました'
  } catch (error: unknown) {
    errorMessage.value = error instanceof Error ? error.message : 'レビューを投稿できませんでした'
  } finally {
    saving.value = false
  }
}

onMounted(loadReviews)
</script>

<template>
  <section class="reviews" aria-labelledby="product-reviews-heading">
    <h3 id="product-reviews-heading">商品レビュー</h3>
    <p v-if="errorMessage" role="alert">{{ errorMessage }}</p>
    <p v-if="successMessage" role="status">{{ successMessage }}</p>
    <p v-if="loading" role="status">レビューを読み込み中…</p>
    <button v-if="!loaded && !loading" type="button" @click="loadReviews()">再読み込み</button>
    <template v-if="loaded">
      <form v-if="!alreadyPosted" class="review-form" @submit.prevent="submitReview">
        <label for="review-rating">評価</label>
        <select id="review-rating" v-model.number="rating" :disabled="saving">
          <option v-for="value in [5, 4, 3, 2, 1]" :key="value" :value="value">★ {{ value }} / 5</option>
        </select>
        <label for="review-comment">コメント</label>
        <textarea id="review-comment" v-model="comment" rows="3" maxlength="1000" required :disabled="saving" />
        <button type="submit" class="btn" :disabled="loading || saving || !comment.trim()">
          {{ saving ? '投稿中…' : 'レビューを投稿' }}
        </button>
      </form>
      <p v-else-if="!successMessage">この商品には投稿済みです。</p>
      <p v-if="!reviews.length">まだレビューはありません。</p>
      <ul v-else class="review-list">
        <li v-for="review in reviews" :key="review.id">
          <strong>{{ review.authorName }}</strong>
          <span class="stars" :aria-label="`評価 ${review.rating} / 5`">
            {{ '★'.repeat(review.rating) }}{{ '☆'.repeat(5 - review.rating) }}
          </span>
          <p>{{ review.comment }}</p>
        </li>
      </ul>
      <button v-if="nextBeforeId !== null" type="button" :disabled="loading || saving"
        @click="loadReviews(nextBeforeId)">もっと見る</button>
    </template>
  </section>
</template>

<style scoped>
.reviews { margin-top: 20px; padding-top: 16px; border-top: 1px solid var(--input-border); }
.reviews h3 { margin-bottom: 12px; }
.review-list { list-style: none; padding: 0; margin: 0; }
.review-list li { padding: 12px 0; border-bottom: 1px solid var(--input-border); overflow-wrap: anywhere; }
.review-list p { margin-top: 4px; white-space: pre-wrap; }
.stars { margin-inline-start: 8px; color: #8a5000; }
.review-form { display: grid; gap: 8px; margin-top: 16px; }
.review-form select, .review-form textarea {
  font: inherit;
  padding: 8px;
  border: 1px solid var(--input-border);
  border-radius: var(--radius-md);
  background: var(--card-bg);
  color: var(--text-primary);
}
.review-form textarea { resize: vertical; }
.review-form .btn { margin-top: 4px; }
</style>
