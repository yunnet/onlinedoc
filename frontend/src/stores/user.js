import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { login as loginApi, register as registerApi, getCurrentUser } from '@/api/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const username = ref(localStorage.getItem('username') || '')

  const isAuthenticated = computed(() => !!token.value)

  async function login(credentials) {
    const response = await loginApi(credentials)
    if (response.code === 200) {
      token.value = response.data.token
      username.value = response.data.username
      localStorage.setItem('token', token.value)
      localStorage.setItem('username', username.value)
      return { success: true }
    }
    return { success: false, message: response.message }
  }

  async function register(credentials) {
    const response = await registerApi(credentials)
    if (response.code === 200) {
      return { success: true }
    }
    return { success: false, message: response.message }
  }

  function logout() {
    token.value = ''
    username.value = ''
    localStorage.removeItem('token')
    localStorage.removeItem('username')
  }

  return {
    token,
    username,
    isAuthenticated,
    login,
    register,
    logout
  }
})
