import { afterEach, describe, expect, it } from 'vitest'
import router from './index'

const runGuard = path => {
  const guard = router.beforeHooks[0]
  let redirect = null
  guard({ path }, { path: '/' }, target => { redirect = target || null })
  return redirect
}

const signIn = role => {
  localStorage.setItem('health_token', 'test-token')
  localStorage.setItem('health_user', JSON.stringify({ username: 'admin', role }))
}

afterEach(() => localStorage.clear())

describe('administrator console route scope', () => {
  it('exposes user and community moderation pages inside the console shell', () => {
    const shell = router.options.routes.find(route => route.path === '/')
    expect(shell.children.map(route => route.path)).toEqual(['admin/users', 'admin/posts'])
    expect(shell.redirect).toBe('/admin/users')
  })

  it('keeps the login page as the only public route', () => {
    const publicPaths = router.options.routes.filter(route => !route.children).map(route => route.path)
    expect(publicPaths).toEqual(['/login', '*'])
  })

  it('sends anonymous visitors to the login page', () => {
    expect(runGuard('/admin/users')).toBe('/login')
    expect(runGuard('/login')).toBe(null)
  })

  it('rejects signed-in accounts that are not administrators', () => {
    signIn('USER')
    expect(runGuard('/admin/users')).toBe('/login')
  })

  it('lets administrators reach the console', () => {
    signIn('ADMIN')
    expect(runGuard('/admin/users')).toBe(null)
  })
})
