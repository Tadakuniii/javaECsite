<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { submitAuthenticationForm } from '../services/authenticationApi'
import { getAvailableProducts, type HealthProduct, type ProductCategory } from '../services/productApi'
import { addProductToCart, checkoutShoppingCart, emptyShoppingCart, getShoppingCart } from '../services/shoppingCartApi'
import ProductIllustration from './ProductIllustration.vue'
import ProductReviews from './ProductReviews.vue'
import ShoppingCartDrawer from './ShoppingCartDrawer.vue'

defineProps<{ username: string; administrator: boolean }>()
const emit = defineEmits<{
  (e: 'logout-success'): void
  (e: 'open-product-management'): void
  (e: 'open-procurement-management'): void
  (e: 'open-order-history', purchased: boolean): void
}>()
const categories: ('すべて' | ProductCategory)[] = ['すべて', 'サプリメント', '食品・飲料', '健康グッズ']
const selectedCategory = ref<(typeof categories)[number]>('すべて')
const products = ref<HealthProduct[]>([])
const favoriteIds = ref(new Set<number>())
const favoriteUpdates = ref(new Set<number>())
const favoritesOnly = ref(false)
const favoritesReady = ref(false)
const favoriteError = ref('')
const productLoadingError = ref('')
const isLoadingProducts = ref(true)
const searchQuery = ref('')
const selectedProduct = ref<HealthProduct | null>(null)
const failedProductImageIds = ref<Set<number>>(new Set())
const productDialog = ref<HTMLDialogElement | null>(null)
const logoutError = ref('')
const isLoggingOut = ref(false)
const cart = ref(emptyShoppingCart())
const isCartOpen = ref(false)
const cartMessage = ref('')
const cartError = ref('')
const addingProductId = ref<number>()
const isCheckingOut = ref(false)
const cartOpenButton = ref<HTMLElement>()
const headerCartButton = ref<HTMLButtonElement>()
const cartToast = ref<HTMLElement>()
let cartMessageTimer: ReturnType<typeof setTimeout> | undefined
const priceFormatter = new Intl.NumberFormat('ja-JP', { style: 'currency', currency: 'JPY' })

watch(cartMessage, async message => {
  await nextTick()
  const toast = cartToast.value
  if (!toast) return
  if (message && !toast.matches(':popover-open')) toast.showPopover()
  else if (!message && toast.matches(':popover-open')) toast.hidePopover()
})

const visibleProducts = computed(() => {
  const query = searchQuery.value.trim().toLocaleLowerCase('ja-JP')
  return products.value.filter(product =>
    (selectedCategory.value === 'すべて' || product.category === selectedCategory.value)
    && (!favoritesOnly.value || favoriteIds.value.has(product.id))
    && (!query || `${product.name} ${product.category} ${product.description}`.toLocaleLowerCase('ja-JP').includes(query)),
  )
})

/** ログイン後にDBから販売中の商品を読み込む。 */
onMounted(async () => {
  const loadProducts = async () => {
    try {
      products.value = await getAvailableProducts()
    } catch (error: unknown) {
      productLoadingError.value = error instanceof Error ? error.message : '商品情報を取得できませんでした'
    } finally {
      isLoadingProducts.value = false
    }
  }
  const loadCart = async () => {
    try {
      cart.value = await getShoppingCart()
    } catch (error: unknown) {
      cartError.value = error instanceof Error ? error.message : '買い物カゴを取得できませんでした'
    }
  }
  await Promise.allSettled([loadProducts(), loadCart(), loadFavorites()])
})

async function loadFavorites() {
  favoriteError.value = ''
  try {
    const response = await fetch('/api/favorites', { credentials: 'same-origin' })
    if (!response.ok) throw new Error()
    favoriteIds.value = new Set(await response.json() as number[])
    favoritesReady.value = true
  } catch {
    favoriteError.value = 'お気に入りを読み込めませんでした'
  }
}

async function toggleFavorite(productId: number) {
  if (!favoritesReady.value || favoriteUpdates.value.has(productId)) return
  const favorite = !favoriteIds.value.has(productId)
  favoriteUpdates.value.add(productId)
  favoriteError.value = ''
  try {
    const result = await submitAuthenticationForm(`/api/favorites/${productId}`, { favorite: String(favorite) })
    if (result.status !== 'SUCCESS') throw new Error()
    if (favorite) favoriteIds.value.add(productId)
    else favoriteIds.value.delete(productId)
  } catch {
    favoriteError.value = 'お気に入りを更新できませんでした。もう一度お試しください。'
  } finally {
    favoriteUpdates.value.delete(productId)
  }
}

const openCart = (event: Event) => {
  cartOpenButton.value = event.currentTarget instanceof HTMLElement ? event.currentTarget : undefined
  isCartOpen.value = true
}

const closeCart = async () => {
  isCartOpen.value = false
  await nextTick()
  if (cartOpenButton.value?.isConnected) cartOpenButton.value.focus()
  else headerCartButton.value?.focus()
  cartOpenButton.value = undefined
}

/** 商品を1点追加し、ヘッダーのカゴ件数と内容を更新する。 */
const addToCart = async (product: HealthProduct) => {
  addingProductId.value = product.id
  cartError.value = ''
  cartMessage.value = ''
  try {
    cart.value = await addProductToCart(product.id)
    cartMessage.value = `${product.name}を買い物カゴに追加しました`
    if (cartMessageTimer) clearTimeout(cartMessageTimer)
    cartMessageTimer = setTimeout(() => { cartMessage.value = '' }, 5000)
  } catch (error: unknown) {
    cartError.value = error instanceof Error ? error.message : '買い物カゴに追加できませんでした'
  } finally {
    addingProductId.value = undefined
  }
}

/** カゴの内容を注文として確定し、注文履歴画面へ移動する。 */
const checkout = async () => {
  if (isCheckingOut.value) return
  cartError.value = ''
  isCheckingOut.value = true
  try {
    await checkoutShoppingCart()
    cart.value = emptyShoppingCart()
    isCartOpen.value = false
    emit('open-order-history', true)
  } catch (error: unknown) {
    cartError.value = error instanceof Error ? error.message : '購入手続きを完了できませんでした'
  } finally {
    isCheckingOut.value = false
  }
}

onBeforeUnmount(() => {
  if (cartMessageTimer) clearTimeout(cartMessageTimer)
})

/** 選択商品の情報を表示し、ダイアログ内へフォーカスを移す。 */
const openProductDetails = async (product: HealthProduct) => {
  selectedProduct.value = product
  await nextTick()
  productDialog.value?.showModal()
}

/** 商品情報を閉じ、元の商品ボタンへフォーカスを戻す。 */
const closeProductDetails = () => { productDialog.value?.close() }

const updateProductRating = (product: HealthProduct, rating: number) => {
  const previousTotal = (product.averageRating ?? 0) * product.reviewCount
  product.reviewCount += 1
  product.averageRating = (previousTotal + rating) / product.reviewCount
}

/** 読み込めない商品画像を記録し、代替イラストへ切り替える。 */
const handleProductImageError = (productId: number) => {
  failedProductImageIds.value = new Set([...failedProductImageIds.value, productId])
}

/** 検索語とカテゴリの絞り込みを解除する。 */
const resetProductFilters = () => {
  searchQuery.value = ''
  selectedCategory.value = 'すべて'
  favoritesOnly.value = false
}

/** サーバーのログイン状態を破棄してログイン画面へ戻る。 */
const handleLogout = async () => {
  logoutError.value = ''
  isLoggingOut.value = true
  try {
    await submitAuthenticationForm('/api/logout')
    emit('logout-success')
  } catch (error: unknown) {
    logoutError.value = error instanceof Error ? error.message : 'ログアウトに失敗しました'
  } finally {
    isLoggingOut.value = false
  }
}
</script>

<template>
  <div class="main-menu">
    <header class="menu-header">
      <div class="shop-brand">
        <img src="/himalaya.png" alt="ヒマラヤ" class="brand-logo" />
        <div><span class="brand-name">Web Shop</span><span class="brand-caption">サプリメントと健康雑貨</span></div>
      </div>
      <div class="account-menu">
        <p class="welcome-message">ようこそ、<strong>{{ username }}</strong> 様</p>
        <button ref="headerCartButton" type="button" class="cart-button" aria-label="買い物カゴを開く" @click="openCart">
          <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M3 4h2l2.1 10.2a2 2 0 0 0 2 1.6h7.8a2 2 0 0 0 2-1.6L20 7H6"/><circle cx="10" cy="20" r="1"/><circle cx="17" cy="20" r="1"/></svg>
          <span>カゴ</span><strong v-if="cart.totalQuantity">{{ cart.totalQuantity }}</strong>
        </button>
        <button type="button" class="logout-button" @click="emit('open-order-history', false)">注文履歴</button>
        <button v-if="administrator" type="button" class="logout-button" @click="emit('open-product-management')">
          商品管理
        </button>
        <button v-if="administrator" type="button" class="logout-button" @click="emit('open-procurement-management')">
          発注管理
        </button>
        <button type="button" class="logout-button" :disabled="isLoggingOut" @click="handleLogout">
          {{ isLoggingOut ? 'ログアウト中…' : 'ログアウト' }}
        </button>
      </div>
    </header>
    <div v-if="logoutError" class="alert alert-danger" role="alert">{{ logoutError }}</div>
    <div v-if="cartError" class="alert alert-danger" role="alert">{{ cartError }}</div>
    <Teleport to="body">
        <div ref="cartToast" class="cart-toast" role="status" popover="manual">
          <span class="toast-check" aria-hidden="true">✓</span>
          <div><strong>カゴに追加しました</strong><p>{{ cartMessage }}</p></div>
          <button type="button" @click="openCart($event); cartMessage = ''">カゴを見る</button>
          <button type="button" class="toast-close" aria-label="通知を閉じる" @click="cartMessage = ''">×</button>
        </div>
    </Teleport>

    <section class="welcome-card card" aria-labelledby="menu-title">
      <div class="welcome-copy">
        <span class="section-label">毎日の健康と暮らしに</span>
        <h1 id="menu-title">健やかな毎日を、<br />あなたらしく。</h1>
        <p>サプリメントから、暮らしに寄り添う健康グッズまで。<br class="desktop-break" />日々の習慣に取り入れたいアイテムを見つけてみませんか。</p>
        <a href="#product-list" class="browse-products">商品を見る <span aria-hidden="true">↓</span></a>
      </div>
      <div class="welcome-art" aria-hidden="true">
        <div class="art-circle"></div>
        <div class="hero-tea"><ProductIllustration kind="tea" label="HERBAL TEA" accent-color="#689b87" /></div>
        <div class="hero-bottle"><ProductIllustration kind="bottle" label="VITAMIN C" accent-color="#7881b9" /></div>
        <span class="art-sparkle sparkle-one">✦</span><span class="art-sparkle sparkle-two">✦</span>
      </div>
    </section>

    <section id="product-list" class="products-section" aria-labelledby="products-title">
      <div class="products-heading">
        <div><span class="section-label">お気に入りのアイテムを探す</span><h2 id="products-title">商品一覧</h2></div>
        <span class="sample-label">サンプル商品</span>
      </div>
      <div class="product-toolbar">
        <div class="category-filters" role="group" aria-label="商品の絞り込み">
          <button v-for="category in categories" :key="category" type="button"
            :class="['category-button', { selected: selectedCategory === category }]"
            :aria-pressed="selectedCategory === category" @click="selectedCategory = category">{{ category }}</button>
          <button type="button" :class="['category-button', { selected: favoritesOnly }]"
            :aria-pressed="favoritesOnly" :disabled="!favoritesReady"
            @click="favoritesOnly = !favoritesOnly">お気に入りのみ</button>
        </div>
        <div class="search-field">
          <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5" /><path d="m16 16 4 4" /></svg>
          <input v-model="searchQuery" type="search" aria-label="商品を検索" placeholder="商品を検索" />
        </div>
      </div>
      <div v-if="favoriteError" class="alert alert-danger" role="alert">
        {{ favoriteError }}
        <button v-if="!favoritesReady" type="button" @click="loadFavorites">再読み込み</button>
      </div>
      <p v-if="isLoadingProducts" class="product-count" role="status">商品を読み込んでいます…</p>
      <div v-else-if="productLoadingError" class="alert alert-danger" role="alert">{{ productLoadingError }}</div>
      <template v-else>
      <p class="product-count" role="status">{{ visibleProducts.length }}件の商品</p>
      <div v-if="visibleProducts.length" class="product-grid">
        <article v-for="product in visibleProducts" :key="product.productCode" class="product-card card">
          <div class="product-art" :style="{ '--product-accent': product.accentColor }">
            <button type="button" class="favorite-button" :aria-label="`${product.name}をお気に入りに登録`"
              :aria-pressed="favoriteIds.has(product.id)" :disabled="!favoritesReady || favoriteUpdates.has(product.id)"
              @click="toggleFavorite(product.id)">
              <span aria-hidden="true">{{ favoriteIds.has(product.id) ? '♥' : '♡' }}</span>
            </button>
            <img v-if="product.imageUrl && !failedProductImageIds.has(product.id)"
              :src="product.imageUrl" :alt="product.name" class="product-image"
              @error="handleProductImageError(product.id)" />
            <ProductIllustration v-else :kind="product.illustration" :label="product.label" :accent-color="product.accentColor" />
          </div>
          <div class="product-content">
            <span class="product-category">{{ product.category }}</span>
            <h3>{{ product.name }}</h3>
            <p v-if="product.averageRating !== null && product.reviewCount > 0" class="product-rating">
              <span class="rating-stars" aria-hidden="true">★★★★★<span
                :style="{ width: `${product.averageRating * 20}%` }">★★★★★</span></span>
              <span>{{ product.averageRating.toFixed(1) }} / 5（{{ product.reviewCount }}件）</span>
            </p>
            <p v-else class="product-rating">レビューなし</p>
            <p class="product-size">{{ product.size }}</p>
            <div class="product-bottom"><p class="product-price">{{ priceFormatter.format(product.price) }}<span>（税込）</span></p></div>
            <div class="product-actions">
              <button type="button" class="product-details-button" :aria-label="`${product.name}の詳細を見る`" @click="openProductDetails(product)">詳細を見る</button>
              <button type="button" class="add-cart-button" :disabled="addingProductId === product.id || product.stockQuantity === 0" @click="addToCart(product)">
                {{ product.stockQuantity === 0 ? '在庫切れ' : addingProductId === product.id ? '追加中…' : '買い物カゴに追加' }}
              </button>
            </div>
          </div>
        </article>
      </div>
      <div v-else class="empty-products card">
        <h3>{{ favoritesOnly && !favoriteIds.size ? 'お気に入りの商品はまだありません' : '条件に合う商品が見つかりませんでした' }}</h3>
        <button type="button" class="btn btn-secondary" @click="resetProductFilters">絞り込みを解除</button>
      </div>
      </template>
      <p class="sample-note">掲載商品・価格はサンプルです。</p>
    </section>
    <footer class="menu-footer">Web Shop <span>毎日の暮らしに、健やかな選択を。</span></footer>

    <dialog ref="productDialog" class="product-dialog" aria-labelledby="product-detail-title" @close="selectedProduct = null">
      <div v-if="selectedProduct" class="dialog-content">
        <button type="button" class="dialog-close" aria-label="商品詳細を閉じる" autofocus @click="closeProductDetails">×</button>
        <div class="detail-art" :style="{ '--product-accent': selectedProduct.accentColor }">
          <img v-if="selectedProduct.imageUrl && !failedProductImageIds.has(selectedProduct.id)"
            :src="selectedProduct.imageUrl" :alt="selectedProduct.name" class="product-image"
            @error="handleProductImageError(selectedProduct.id)" />
          <ProductIllustration v-else :kind="selectedProduct.illustration" :label="selectedProduct.label" :accent-color="selectedProduct.accentColor" />
        </div>
        <span class="product-category">{{ selectedProduct.category }}</span>
        <h2 id="product-detail-title">{{ selectedProduct.name }}</h2>
        <p class="detail-description">{{ selectedProduct.description }}</p>
        <dl class="product-specifications"><div><dt>内容量・サイズ</dt><dd>{{ selectedProduct.size }}</dd></div><div><dt>価格（税込）</dt><dd>{{ priceFormatter.format(selectedProduct.price) }}</dd></div></dl>
        <p class="sample-note">商品情報はサンプルです。</p>
        <button type="button" class="btn" :disabled="addingProductId === selectedProduct.id || selectedProduct.stockQuantity === 0" @click="addToCart(selectedProduct)">
          {{ selectedProduct.stockQuantity === 0 ? '在庫切れ' : addingProductId === selectedProduct.id ? '追加中…' : '買い物カゴに追加' }}
        </button>
        <ProductReviews :key="selectedProduct.id" :product-id="selectedProduct.id"
          @posted="updateProductRating(selectedProduct, $event)" />
        <button type="button" class="detail-back-button" @click="closeProductDetails">商品一覧に戻る</button>
      </div>
    </dialog>
    <Teleport to="body">
      <ShoppingCartDrawer v-if="isCartOpen" :cart="cart" :products="products" :external-error="cartError" :checking-out="isCheckingOut"
        @close="closeCart" @updated="cart = $event" @add="addToCart" @checkout="checkout" @clear-external-error="cartError = ''" />
    </Teleport>
  </div>
</template>

<style scoped>
.main-menu { width: 100%; padding-top: 12px; }
.menu-header { display: flex; justify-content: space-between; align-items: center; gap: 24px; margin-bottom: 28px; }
.shop-brand, .account-menu { display: flex; align-items: center; gap: 16px; }
.brand-logo { width: 62px; height: 48px; object-fit: contain; border-radius: 8px; }
.brand-name { display: block; font-size: 23px; font-weight: 700; letter-spacing: -0.5px; }
.brand-caption { display: block; font-size: 11px; color: var(--text-secondary); margin-top: 2px; }
.welcome-message { font-size: 13px; overflow-wrap: anywhere; }
.welcome-message strong { color: var(--text-primary); }
.logout-button { padding: 9px 14px; background: var(--card-bg); border: 1px solid var(--input-border); border-radius: var(--radius-md); color: var(--text-primary); font: inherit; font-size: 12px; cursor: pointer; white-space: nowrap; }
.logout-button:hover { border-color: var(--primary); color: var(--primary); }
.logout-button:disabled { cursor: wait; opacity: 0.6; }
.cart-button { position: relative; display: inline-flex; align-items: center; gap: 5px; padding: 8px 10px; border: 1px solid var(--input-border); border-radius: var(--radius-md); background: var(--card-bg); color: var(--text-primary); font: inherit; font-size: 12px; cursor: pointer; }.cart-button:hover { border-color: var(--primary); color: var(--primary); }.cart-button svg { width: 20px; height: 20px; stroke: currentColor; stroke-width: 1.7; }.cart-button strong { position: absolute; top: -8px; right: -8px; min-width: 20px; height: 20px; display: grid; place-items: center; padding: 0 5px; border-radius: 12px; background: var(--primary); color: white; font-size: 10px; }
.cart-toast { position: fixed; z-index: 120; inset: 24px 24px auto auto; margin: 0; width: min(430px, calc(100% - 32px)); grid-template-columns: auto 1fr auto auto; align-items: center; gap: 12px; padding: 15px 16px; border: 1px solid color-mix(in srgb, var(--success) 35%, transparent); border-radius: var(--radius-md); background: var(--card-bg); color: var(--text-primary); box-shadow: var(--shadow-lg); }.cart-toast:popover-open { display: grid; }.toast-check { width: 30px; height: 30px; display: grid; place-items: center; border-radius: 50%; background: var(--success-bg); color: var(--success); font-weight: 700; }.cart-toast strong { display: block; color: var(--text-primary); font-size: 13px; }.cart-toast p { margin-top: 2px; font-size: 11px; line-height: 1.5; }.cart-toast > button:not(.toast-close) { padding: 8px 10px; border: 0; border-radius: 7px; background: var(--primary); color: white; font: inherit; font-size: 11px; font-weight: 600; cursor: pointer; white-space: nowrap; }.toast-close { border: 0; background: transparent; color: var(--text-secondary); font-size: 20px; cursor: pointer; }
.welcome-card { display: grid; grid-template-columns: 1.4fr 1fr; align-items: center; padding: 44px 48px; overflow: hidden; background: linear-gradient(115deg, var(--card-bg), var(--primary-glow)); }
.welcome-card:hover { transform: none; }
.section-label { display: block; color: var(--primary); font-size: 12px; font-weight: 600; letter-spacing: 0.08em; margin-bottom: 12px; }
.welcome-copy h1 { font-size: clamp(29px, 3.8vw, 44px); text-align: left; line-height: 1.45; letter-spacing: 0.025em; margin-bottom: 16px; }
.welcome-copy p { font-size: 13px; line-height: 1.9; }
.browse-products { display: inline-flex; gap: 32px; align-items: center; margin-top: 24px; padding: 12px 20px; background: var(--primary); color: white; text-decoration: none; border-radius: var(--radius-md); font-size: 13px; font-weight: 600; box-shadow: 0 6px 16px var(--primary-glow); }
.browse-products:hover { background: var(--primary-hover); }
.welcome-art { height: 260px; position: relative; }
.art-circle { position: absolute; width: 240px; height: 240px; border-radius: 50%; background: var(--card-bg); left: 50%; top: 50%; transform: translate(-50%, -50%); border: 1px solid var(--card-border); }
.hero-tea { position: absolute; width: 260px; height: 240px; left: calc(50% - 180px); top: 0; transform: rotate(-10deg); }
.hero-bottle { position: absolute; width: 245px; height: 230px; left: calc(50% - 65px); top: 45px; transform: rotate(12deg); }
.art-sparkle { position: absolute; color: var(--primary); opacity: 0.6; font-size: 24px; }
.sparkle-one { left: 18%; top: 16px; }.sparkle-two { right: 8%; bottom: 10px; font-size: 16px; }
.products-section { margin-top: 40px; scroll-margin-top: 24px; }
.products-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 22px; gap: 16px; }
.products-heading .section-label { margin-bottom: 6px; }
.products-heading h2 { text-align: left; color: var(--text-primary); font-size: 25px; font-weight: 700; margin: 0; }
.sample-label { background: var(--card-bg); border: 1px solid var(--card-border); padding: 5px 10px; border-radius: 20px; font-size: 11px; color: var(--text-secondary); white-space: nowrap; }
.product-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 20px; flex-wrap: wrap; }
.category-filters { display: flex; flex-wrap: wrap; gap: 8px; }
.product-art { position: relative; }
.favorite-button {
  position: absolute;
  z-index: 1;
  top: 12px;
  right: 12px;
  width: 44px;
  height: 44px;
  border: 1px solid var(--input-border);
  border-radius: 50%;
  background: var(--card-bg);
  color: var(--text-primary);
  font: inherit;
  font-size: 24px;
  cursor: pointer;
}
.favorite-button[aria-pressed="true"] { color: #ad294e; }
.favorite-button:disabled { opacity: .6; cursor: default; }
.category-button { padding: 10px 16px; border: 1px solid var(--input-border); background: var(--card-bg); color: var(--text-secondary); border-radius: 24px; font: inherit; font-size: 12px; font-weight: 500; cursor: pointer; }
.category-button.selected { color: white; background: var(--primary); border-color: var(--primary); }
.category-button:hover:not(.selected) { color: var(--primary); border-color: var(--primary); }
.search-field { display: flex; gap: 8px; align-items: center; padding: 10px 12px; background: var(--input-bg); border: 1px solid var(--input-border); border-radius: var(--radius-md); width: 230px; }
.search-field:focus-within { border-color: var(--primary); box-shadow: 0 0 0 3px var(--primary-glow); }
.search-field svg { width: 18px; height: 18px; stroke: var(--text-secondary); stroke-width: 1.7; flex-shrink: 0; }
.search-field input { border: 0; outline: 0; color: var(--text-primary); background: transparent; font: inherit; font-size: 13px; width: 100%; min-width: 0; }
.product-count { margin: 16px 0 12px; font-size: 12px; }
.product-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 22px; }
.product-card { padding: 0; overflow: hidden; }
.product-art, .detail-art { background: color-mix(in srgb, var(--product-accent) 12%, var(--input-bg)); }
.product-art { height: 210px; padding: 6px 20px; border-bottom: 1px solid var(--card-border); }
.product-image { width: 100%; height: 100%; object-fit: contain; }
.product-content { padding: 22px; }
.product-category { display: block; font-size: 11px; color: var(--primary); margin-bottom: 9px; font-weight: 600; }
.product-content h3 { color: var(--text-primary); font-size: 17px; font-weight: 600; line-height: 1.5; }
.product-size { font-size: 12px; margin-top: 6px; }
.product-price { font-size: 22px; color: var(--text-primary); font-weight: 600; margin-top: 18px; }
.product-price span { font-size: 10px; color: var(--text-secondary); font-weight: 400; margin-left: 6px; }
.product-rating { display: flex; align-items: center; gap: 8px; color: var(--text-secondary); font-size: 12px; }
.rating-stars { position: relative; display: inline-block; color: var(--text-secondary); font-size: 15px; }
.rating-stars > span { position: absolute; inset: 0 auto 0 0; overflow: hidden; white-space: nowrap; color: #8a5000; }
.product-actions { display: grid; grid-template-columns: .8fr 1.2fr; gap: 8px; margin-top: 16px; }.product-details-button, .add-cart-button { width: 100%; padding: 11px 8px; border: 1px solid var(--input-border); border-radius: var(--radius-md); font: inherit; font-size: 11px; font-weight: 600; cursor: pointer; }.product-details-button { color: var(--primary); background: transparent; }.add-cart-button { color: white; background: var(--primary); border-color: var(--primary); }.add-cart-button:hover { background: var(--primary-hover); }.add-cart-button:disabled { cursor: wait; opacity: .55; }
.product-details-button:hover { background: var(--primary-glow); border-color: var(--primary); }
.empty-products { text-align: center; padding: 40px 20px; }
.empty-products h3 { font-size: 17px; margin-bottom: 12px; }.empty-products p { font-size: 13px; }
.empty-products .btn { max-width: 220px; margin-top: 22px; }
.sample-note { font-size: 11px; text-align: center; margin-top: 22px; }
.menu-footer { display: flex; justify-content: space-between; gap: 20px; padding: 24px 0 12px; margin-top: 24px; border-top: 1px solid var(--input-border); color: var(--text-secondary); font-size: 12px; }
.menu-footer span { font-size: 11px; }
.product-dialog { margin: auto; padding: 0; width: min(440px, calc(100% - 32px)); max-height: calc(100dvh - 40px); border: 1px solid var(--card-border); border-radius: var(--radius-lg); background: var(--input-bg); color: var(--text-primary); box-shadow: var(--shadow-lg); }
.product-dialog::backdrop { background: rgba(15, 23, 42, 0.5); backdrop-filter: blur(4px); }
.dialog-content { padding: 28px; position: relative; }
.dialog-close { position: absolute; top: 12px; right: 12px; width: 34px; height: 34px; font-size: 25px; color: var(--text-secondary); background: var(--card-bg); border: 1px solid var(--input-border); border-radius: 50%; cursor: pointer; }
.detail-art { height: 210px; border-radius: 10px; margin-bottom: 22px; }
.dialog-content h2 { color: var(--text-primary); text-align: left; font-size: 22px; margin-bottom: 14px; }
.detail-description { font-size: 13px; }
.product-specifications { margin-top: 20px; font-size: 13px; }
.product-specifications div { display: flex; justify-content: space-between; gap: 12px; border-bottom: 1px solid var(--input-border); padding: 12px 0; }
.product-specifications dt { color: var(--text-secondary); }
.dialog-content .btn { margin-top: 20px; font-size: 13px; }
.detail-back-button { width: 100%; margin-top: 8px; padding: 10px; border: 0; background: transparent; color: var(--primary); cursor: pointer; }
button:focus-visible, a:focus-visible { outline: 3px solid var(--primary); outline-offset: 3px; }
@media (max-width: 900px) {
  .welcome-card { padding: 32px; grid-template-columns: 1.4fr 1fr; }
  .welcome-art { transform: scale(0.85); }
  .product-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .account-menu { gap: 10px; }
}
@media (max-width: 600px) {
  .menu-header { flex-direction: column; align-items: stretch; gap: 18px; margin-bottom: 20px; }
  .account-menu { justify-content: space-between; }.brand-logo { width: 50px; height: 40px; }
  .brand-name { font-size: 21px; }.welcome-message { font-size: 12px; }
  .welcome-card { grid-template-columns: 1fr; padding: 28px 24px 12px; }
  .welcome-copy h1 { font-size: 30px; }.welcome-copy p { font-size: 12px; }
  .welcome-art { height: 230px; transform: scale(0.75); margin: 0; }
  .desktop-break { display: none; }.browse-products { margin-top: 20px; }
  .products-section { margin-top: 30px; }.products-heading h2 { font-size: 23px; }
  .product-toolbar { gap: 14px; }.search-field { width: 100%; }
  .category-button { padding: 9px 12px; font-size: 11px; }
  .product-grid { grid-template-columns: 1fr; gap: 18px; }
  .product-art { height: 210px; }.product-content { padding: 20px; }
  .menu-footer { flex-direction: column; gap: 6px; }.sample-note { line-height: 1.8; }
  .cart-toast { top: 12px; right: 16px; grid-template-columns: auto 1fr auto; }.cart-toast > button:not(.toast-close) { grid-column: 2 / 3; }.toast-close { grid-column: 3; grid-row: 1; }
}
@media (prefers-reduced-motion: reduce) { .product-card { transition: none; }.product-card:hover { transform: none; } }
</style>
