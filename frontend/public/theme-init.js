(() => {
  const root = document.documentElement;
  let preference = 'system';
  try {
    const saved = localStorage.getItem('reprumo.theme');
    if (saved === 'system' || saved === 'light' || saved === 'dark') {
      preference = saved;
    } else if (saved !== null) {
      root.setAttribute('data-theme-storage-error', 'invalid');
    }
  } catch (error) {
    if (
      !(error instanceof DOMException) ||
      !['SecurityError', 'QuotaExceededError'].includes(error.name)
    ) {
      throw error;
    }
    root.setAttribute('data-theme-storage-error', 'unavailable');
  }
  root.setAttribute('data-theme', preference);
})();
