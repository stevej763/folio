// Apply the saved theme (System / Light / Dark) before first paint, so there's no flash of the wrong
// one. Same key as src/hooks/useTheme.ts. A file rather than an inline script, so the
// Content-Security-Policy can stay script-src 'self'.
try {
  var theme = localStorage.getItem('folio-theme')
  if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme
} catch {}
