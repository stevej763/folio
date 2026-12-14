import { describe, expect, it } from 'vitest'
import { httpsUrl } from './links'

describe('httpsUrl', () => {
  it('keeps absolute https links', () => {
    expect(httpsUrl('https://www.bbc.co.uk/news/business-1')).toBe('https://www.bbc.co.uk/news/business-1')
  })

  it('drops anything else', () => {
    expect(httpsUrl('http://example.com/story')).toBeUndefined()
    expect(httpsUrl('javascript:alert(1)')).toBeUndefined()
    expect(httpsUrl(' javascript:alert(1)')).toBeUndefined()
    expect(httpsUrl('data:text/html,<script>alert(1)</script>')).toBeUndefined()
    expect(httpsUrl('/relative/story')).toBeUndefined()
    expect(httpsUrl('')).toBeUndefined()
    expect(httpsUrl(null)).toBeUndefined()
  })
})
