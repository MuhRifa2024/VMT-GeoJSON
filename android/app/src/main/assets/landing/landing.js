// Mencegah ketukan ganda membuka layar peta dua kali.
const openMap = document.querySelector('a[href="vmt://map"]');

openMap?.addEventListener('click', (event) => {
  if (openMap.getAttribute('aria-disabled') === 'true') {
    event.preventDefault();
    return;
  }
  openMap.setAttribute('aria-disabled', 'true');
  setTimeout(() => openMap.removeAttribute('aria-disabled'), 1000);
});
