(() => {
  'use strict';

  const root = document.documentElement;
  const themeButton = document.querySelector('.theme-toggle');
  const copyButton = document.querySelector('.copy-button');
  const copyStatus = document.querySelector('.copy-status');

  function setTheme(theme) {
    const dark = theme === 'dark';
    root.dataset.theme = theme;
    themeButton.textContent = dark ? 'Light theme' : 'Dark theme';
    themeButton.setAttribute('aria-label', `Switch to ${dark ? 'light' : 'dark'} theme`);
  }

  let savedTheme = null;
  try {
    savedTheme = localStorage.getItem('cleanpipe-theme');
  } catch {
    // Theme selection also works when browser storage is unavailable.
  }

  setTheme(savedTheme === 'dark' || savedTheme === 'light'
    ? savedTheme
    : (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'));

  themeButton.addEventListener('click', () => {
    const theme = root.dataset.theme === 'dark' ? 'light' : 'dark';
    setTheme(theme);
    try {
      localStorage.setItem('cleanpipe-theme', theme);
    } catch {
      // Ignore storage errors without disabling the theme switch.
    }
  });

  copyButton.addEventListener('click', async () => {
    const commands = document.getElementById('build-command').textContent.trim();
    try {
      if (!navigator.clipboard || !window.isSecureContext) {
        throw new Error('Clipboard API unavailable');
      }
      await navigator.clipboard.writeText(commands);
      copyStatus.textContent = 'Build commands copied.';
    } catch {
      copyStatus.textContent = 'Automatic copying is unavailable. Select the commands above to copy them.';
    }
  });
})();
