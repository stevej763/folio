import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { feedItem } from '../test/fixtures'
import { NewsTicker } from './NewsTicker'

describe('NewsTicker', () => {
  it('links each headline to its source in a new tab, with symbol and RNS badges', () => {
    const items = [
      feedItem('news-1', new Date().toISOString(), { title: 'Vodafone completes tower sale' }),
      feedItem('filing-2', new Date().toISOString(), { kind: 'FILING', source: 'RNS', title: 'Q3 Trading Update' }),
    ]
    render(<NewsTicker items={items} connected />)

    // Rendered twice for the seamless loop; the copy is hidden from screen readers.
    const links = screen.getAllByRole('link', { name: 'Vodafone completes tower sale' })
    expect(links).toHaveLength(1)
    expect(links[0]).toHaveAttribute('target', '_blank')
    expect(links[0]).toHaveAttribute('rel', 'noopener noreferrer')
    expect(screen.getAllByText('RNS', { exact: true })[0]).toBeInTheDocument()
    expect(screen.getByTitle('Live updates on')).toBeInTheDocument()
  })

  it('says when there is nothing yet', () => {
    render(<NewsTicker items={[]} connected={false} />)
    expect(screen.getByText(/No recent news/)).toBeInTheDocument()
  })
})
