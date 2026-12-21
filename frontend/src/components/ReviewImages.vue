<script setup>
// 评价图片上传：与 V1 的 ImageUploader 视觉一致，但走 V2 的 /reviews/images
// （V1 图片接口的 targetType 枚举里没有评价图片这一档）。
import { ref } from 'vue'
import { uploadReviewImage } from '@/api/v2/reviews'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  max: { type: Number, default: 3 },
  disabled: { type: Boolean, default: false },
})

const emit = defineEmits(['update:modelValue'])

const input = ref(null)
const uploading = ref(false)
const error = ref('')

function pick() {
  if (props.disabled || uploading.value) return
  input.value?.click()
}

async function onChange(event) {
  const files = Array.from(event.target.files || [])
  event.target.value = ''
  if (!files.length) return

  const list = [...props.modelValue]
  const remain = props.max - list.length
  if (remain <= 0) {
    error.value = `最多上传 ${props.max} 张图片`
    return
  }

  uploading.value = true
  error.value = ''
  try {
    for (const file of files.slice(0, remain)) {
      if (!/^image\/(jpeg|png|webp)$/.test(file.type)) {
        error.value = '仅支持 JPG / PNG / WebP 格式'
        continue
      }
      if (file.size > 5 * 1024 * 1024) {
        error.value = '单张图片不能超过 5MB'
        continue
      }
      const res = await uploadReviewImage(file)
      if (res?.url) {
        list.push(res.url)
        emit('update:modelValue', [...list])
      }
    }
  } catch (err) {
    error.value = err?.message || '图片上传失败，请重试'
  } finally {
    uploading.value = false
  }
}

function remove(index) {
  if (props.disabled) return
  emit('update:modelValue', props.modelValue.filter((_, i) => i !== index))
}
</script>

<template>
  <div class="review-images">
    <div class="ri-grid">
      <div
        v-for="(url, index) in modelValue"
        :key="url"
        class="ri-item"
        :data-testid="`review-image-${index}`"
      >
        <img :src="url" alt="评价图片" />
        <button
          v-if="!disabled"
          type="button"
          class="ri-remove"
          :data-testid="`review-image-remove-${index}`"
          @click="remove(index)"
        >
          ×
        </button>
      </div>

      <button
        v-if="modelValue.length < max && !disabled"
        type="button"
        class="ri-add"
        :disabled="uploading"
        data-testid="review-image-add"
        @click="pick"
      >
        <span class="ri-plus">{{ uploading ? '…' : '+' }}</span>
        <span class="ri-tip">{{ uploading ? '上传中' : `${modelValue.length}/${max}` }}</span>
      </button>
    </div>

    <input
      ref="input"
      class="ri-input"
      type="file"
      accept="image/jpeg,image/png,image/webp"
      multiple
      :disabled="disabled"
      data-testid="review-images-input"
      @change="onChange"
    />

    <p class="ri-hint">最多 {{ max }} 张，支持 JPG / PNG / WebP，单张不超过 5MB。</p>
    <p v-if="error" class="ri-error" data-testid="review-images-error">{{ error }}</p>
  </div>
</template>

<style scoped>
.review-images { width: 100%; }
.ri-grid { display: flex; flex-wrap: wrap; gap: 10px; }
.ri-item {
  position: relative;
  width: 84px;
  height: 84px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid #e6e7eb;
  background: #fafafa;
}
.ri-item img { width: 100%; height: 100%; object-fit: cover; display: block; }
.ri-remove {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 20px;
  height: 20px;
  line-height: 18px;
  border: none;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 14px;
  cursor: pointer;
}
.ri-add {
  width: 84px;
  height: 84px;
  border: 1px dashed #d6d8de;
  border-radius: 10px;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  cursor: pointer;
  color: #8a8f99;
}
.ri-add:disabled { cursor: progress; opacity: 0.7; }
.ri-plus { font-size: 26px; line-height: 1; }
.ri-tip { font-size: 11px; }
.ri-input { display: none; }
.ri-hint { margin: 8px 0 0; font-size: 12px; color: #9aa0aa; }
.ri-error { margin: 6px 0 0; font-size: 12px; color: #e5484d; }
</style>
