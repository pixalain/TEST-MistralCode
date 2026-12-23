const products = {
  nova: {
    name: 'NØVA One',
    category: 'Compagnie · Humanoïde',
    price: 2490,
    image: 'assets/nova-one.svg',
    badge: 'Best-seller',
    badgeClass: '',
    tagline: 'L’assistant qui anticipe.',
    description: 'NØVA One comprend les routines de votre foyer et coordonne les tâches avec une intelligence contextuelle. Elle vous aide à organiser la journée, accueille vos invités et rend chaque interaction naturelle.',
    features: ['Perception spatiale à 360°', 'Autonomie de 18 heures', 'Intelligence embarquée et données locales']
  },
  luma: {
    name: 'Luma',
    category: 'Nettoyage · 2 en 1',
    price: 799,
    image: 'assets/luma.svg',
    badge: 'Nouveau',
    badgeClass: '',
    tagline: 'La propreté, sans y penser.',
    description: 'Luma cartographie chaque pièce, adapte son aspiration au sol et lave avec la juste quantité d’eau. Elle repère les obstacles, évite vos objets et retourne se recharger en toute autonomie.',
    features: ['Navigation laser et détection d’obstacles', 'Aspiration et lavage adaptatifs', 'Fonctionnement silencieux optimisé']
  },
  milo: {
    name: 'Milo',
    category: 'Cuisine · Assistant',
    price: 1190,
    image: 'assets/milo.svg',
    badge: 'Édition chef',
    badgeClass: '',
    tagline: 'Votre sous-chef personnel.',
    description: 'Milo vous accompagne de la liste de courses au dressage. Il pèse, mélange, surveille les cuissons et adapte chaque recette à vos goûts, à votre matériel et au temps dont vous disposez.',
    features: ['Plus de 800 recettes guidées', 'Balance intégrée précise au gramme', 'Reconnaissance des ingrédients']
  },
  orbit: {
    name: 'Orbit',
    category: 'Sécurité · Surveillance',
    price: 649,
    image: 'assets/orbit.svg',
    badge: 'Sérénité',
    badgeClass: 'product-badge-violet',
    tagline: 'Veiller, sans envahir.',
    description: 'Orbit surveille les accès et détecte les événements inhabituels avec discernement. Son intelligence embarquée distingue les situations utiles des fausses alertes, tandis que les images restent chiffrées chez vous.',
    features: ['Vision nocturne à 360°', 'Détection intelligente des événements', 'Flux vidéo chiffré de bout en bout']
  },
  flora: {
    name: 'Flora',
    category: 'Jardin · Intérieur',
    price: 890,
    image: 'assets/flora.svg',
    badge: 'Botaniste',
    badgeClass: 'product-badge-green',
    tagline: 'La nature, entre de bonnes mains.',
    description: 'Flora identifie vos plantes, mesure leurs besoins et ajuste lumière et arrosage. Elle vous prévient avant que le moindre signe de fatigue n’apparaisse et vous explique chaque geste.',
    features: ['Reconnaissance de 40 variétés', 'Arrosage et lumière automatisés', 'Diagnostic santé des plantes']
  },
  pli: {
    name: 'Pli',
    category: 'Nettoyage · Linge',
    price: 1590,
    image: 'assets/pli.svg',
    badge: 'Gain de temps',
    badgeClass: 'product-badge-gold',
    tagline: 'Le linge plié. Vraiment.',
    description: 'Pli reconnaît les textiles, les trie par catégorie et les plie avec soin. Des chemises aux serviettes, il libère vos étendues et range chaque pièce dans le bon compartiment.',
    features: ['Tri automatique des textiles', 'Jusqu’à 30 pièces pliées par heure', 'Rangement par compartiments']
  }
};

const STORAGE_KEY = 'nova-cart-v1';
const priceFormatter = new Intl.NumberFormat('fr-FR', {
  style: 'currency',
  currency: 'EUR',
  maximumFractionDigits: 0
});
const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');

const cartDrawer = document.querySelector('#cart-drawer');
const drawerOverlay = document.querySelector('#drawer-overlay');
const cartOpenButton = document.querySelector('#cart-open');
const cartCloseButton = document.querySelector('#cart-close');
const cartItems = document.querySelector('#cart-items');
const cartEmpty = document.querySelector('#cart-empty');
const cartSummary = document.querySelector('#cart-summary');
const cartCount = document.querySelector('#cart-count');
const cartTitleCount = document.querySelector('#cart-title-count');
const cartSubtotal = document.querySelector('#cart-subtotal');
const productModal = document.querySelector('#product-modal');
const menuToggle = document.querySelector('#menu-toggle');
const navLinks = document.querySelector('#nav-links');
const toast = document.querySelector('#toast');
const toastMessage = document.querySelector('#toast-message');

let cart = readCart();
let activeProductId = null;
let toastTimer = null;
let lastFocusedElement = null;

function formatPrice(value) {
  return priceFormatter.format(value);
}

function readCart() {
  try {
    const stored = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]');
    if (!Array.isArray(stored)) return [];
    return stored
      .filter(item => item && products[item.id] && Number.isInteger(item.quantity))
      .map(item => ({ id: item.id, quantity: Math.min(10, Math.max(1, item.quantity)) }));
  } catch {
    return [];
  }
}

function saveCart() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(cart));
  } catch {
    return;
  }
}

function getCartCount() {
  return cart.reduce((total, item) => total + item.quantity, 0);
}

function getCartTotal() {
  return cart.reduce((total, item) => total + products[item.id].price * item.quantity, 0);
}

function renderCart() {
  const count = getCartCount();
  cartCount.textContent = count > 99 ? '99+' : String(count);
  cartTitleCount.textContent = `(${count})`;
  cartOpenButton.setAttribute('aria-label', `Ouvrir le panier, ${count} article${count === 1 ? '' : 's'}`);
  cartEmpty.hidden = cart.length > 0;
  cartSummary.hidden = cart.length === 0;
  cartSubtotal.textContent = formatPrice(getCartTotal());
  cartItems.innerHTML = cart.map(item => {
    const product = products[item.id];
    return `
      <article class="cart-item">
        <img class="cart-item-image" src="${product.image}" alt="" width="88" height="88">
        <div class="cart-item-info">
          <h3>${product.name}</h3>
          <p>${formatPrice(product.price)}</p>
          <div class="quantity-control" aria-label="Quantité pour ${product.name}">
            <button type="button" data-cart-action="decrease" data-id="${item.id}" aria-label="Retirer une unité de ${product.name}" ${item.quantity <= 1 ? 'disabled' : ''}><svg class="icon"><use href="#icon-minus"/></svg></button>
            <span aria-live="polite">${item.quantity}</span>
            <button type="button" data-cart-action="increase" data-id="${item.id}" aria-label="Ajouter une unité de ${product.name}" ${item.quantity >= 10 ? 'disabled' : ''}><svg class="icon"><use href="#icon-plus"/></svg></button>
          </div>
        </div>
        <div class="cart-item-end">
          <strong>${formatPrice(product.price * item.quantity)}</strong>
          <button class="remove-item" type="button" data-cart-action="remove" data-id="${item.id}" aria-label="Supprimer ${product.name} du panier"><svg class="icon"><use href="#icon-close"/></svg></button>
        </div>
      </article>`;
  }).join('');
  saveCart();
}

function showToast(message) {
  window.clearTimeout(toastTimer);
  toastMessage.textContent = message;
  toast.classList.add('is-visible');
  toastTimer = window.setTimeout(() => toast.classList.remove('is-visible'), 3400);
}

function bumpCart() {
  cartOpenButton.classList.remove('is-bumping');
  requestAnimationFrame(() => cartOpenButton.classList.add('is-bumping'));
  window.setTimeout(() => cartOpenButton.classList.remove('is-bumping'), 350);
}

function addToCart(id) {
  const product = products[id];
  if (!product) return;
  const existing = cart.find(item => item.id === id);
  if (existing) {
    if (existing.quantity >= 10) {
      showToast('La quantité maximale est de 10 articles par robot.');
      return;
    }
    existing.quantity += 1;
  } else {
    cart.push({ id, quantity: 1 });
  }
  renderCart();
  bumpCart();
  showToast(`${product.name} a rejoint votre panier.`);
}

function changeQuantity(id, amount) {
  const item = cart.find(entry => entry.id === id);
  if (!item) return;
  item.quantity = Math.min(10, Math.max(1, item.quantity + amount));
  renderCart();
}

function removeFromCart(id) {
  const product = products[id];
  cart = cart.filter(item => item.id !== id);
  renderCart();
  if (product) showToast(`${product.name} a été retiré du panier.`);
}

function syncBodyLock() {
  const locked = cartDrawer.classList.contains('is-open') || productModal.open;
  document.body.classList.toggle('no-scroll', locked);
}

function openCart() {
  lastFocusedElement = document.activeElement;
  setMenu(false);
  cartDrawer.inert = false;
  cartDrawer.classList.add('is-open');
  cartDrawer.setAttribute('aria-hidden', 'false');
  cartOpenButton.setAttribute('aria-expanded', 'true');
  drawerOverlay.classList.add('is-visible');
  drawerOverlay.setAttribute('aria-hidden', 'false');
  syncBodyLock();
  cartCloseButton.focus();
}

function closeCart(restoreFocus = true) {
  cartDrawer.classList.remove('is-open');
  cartDrawer.setAttribute('aria-hidden', 'true');
  cartDrawer.inert = true;
  cartOpenButton.setAttribute('aria-expanded', 'false');
  drawerOverlay.classList.remove('is-visible');
  drawerOverlay.setAttribute('aria-hidden', 'true');
  syncBodyLock();
  if (restoreFocus && lastFocusedElement instanceof HTMLElement) lastFocusedElement.focus();
}

function openProduct(id) {
  const product = products[id];
  if (!product) return;
  activeProductId = id;
  document.querySelector('#modal-image').src = product.image;
  document.querySelector('#modal-image').alt = `Robot domestique ${product.name}`;
  document.querySelector('#modal-category').textContent = product.category;
  document.querySelector('#modal-title').textContent = product.name;
  document.querySelector('#modal-tagline').textContent = product.tagline;
  document.querySelector('#modal-description').textContent = product.description;
  document.querySelector('#modal-price').textContent = formatPrice(product.price);
  const badge = document.querySelector('#modal-badge');
  badge.textContent = product.badge;
  badge.className = `product-badge ${product.badgeClass}`.trim();
  document.querySelector('#modal-features').innerHTML = product.features.map(feature => `<li><svg class="icon"><use href="#icon-check"/></svg>${feature}</li>`).join('');
  document.querySelector('#modal-add').innerHTML = `Ajouter · ${formatPrice(product.price)} <svg class="icon"><use href="#icon-bag"/></svg>`;
  if (!productModal.open) productModal.showModal();
  syncBodyLock();
}

function setMenu(open) {
  navLinks.classList.toggle('is-open', open);
  menuToggle.setAttribute('aria-expanded', String(open));
  menuToggle.setAttribute('aria-label', open ? 'Fermer le menu' : 'Ouvrir le menu');
}

function trapCartFocus(event) {
  if (event.key !== 'Tab' || !cartDrawer.classList.contains('is-open')) return;
  const focusable = [...cartDrawer.querySelectorAll('button:not([disabled]), a[href], input:not([disabled])')]
    .filter(element => element.offsetParent !== null);
  if (!focusable.length) return;
  const first = focusable[0];
  const last = focusable[focusable.length - 1];
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault();
    first.focus();
  }
}

document.querySelectorAll('[data-add]').forEach(button => {
  button.addEventListener('click', () => addToCart(button.dataset.add));
});

document.querySelectorAll('[data-product]').forEach(button => {
  button.addEventListener('click', () => openProduct(button.dataset.product));
});

document.querySelectorAll('[data-filter]').forEach(button => {
  button.addEventListener('click', () => {
    const filter = button.dataset.filter;
    let visibleCount = 0;
    document.querySelectorAll('[data-filter]').forEach(filterButton => {
      const active = filterButton === button;
      filterButton.classList.toggle('is-active', active);
      filterButton.setAttribute('aria-pressed', String(active));
    });
    document.querySelectorAll('[data-product-card]').forEach(card => {
      const visible = filter === 'all' || card.dataset.category === filter;
      card.hidden = !visible;
      if (visible) {
        visibleCount += 1;
        card.classList.add('is-visible');
        if (!reducedMotion.matches && card.animate) {
          card.animate([
            { opacity: 0, transform: 'translateY(14px)' },
            { opacity: 1, transform: 'translateY(0)' }
          ], { duration: 380, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' });
        }
      }
    });
    document.querySelector('#results-count').textContent = `${visibleCount} robot${visibleCount === 1 ? '' : 's'}`;
  });
});

cartOpenButton.addEventListener('click', openCart);
cartCloseButton.addEventListener('click', () => closeCart());
drawerOverlay.addEventListener('click', () => closeCart());
document.querySelector('#cart-continue').addEventListener('click', () => closeCart());
document.querySelector('#cart-explore').addEventListener('click', () => {
  closeCart(false);
  document.querySelector('#collection').scrollIntoView({ behavior: reducedMotion.matches ? 'auto' : 'smooth' });
});

cartItems.addEventListener('click', event => {
  const button = event.target.closest('[data-cart-action]');
  if (!button) return;
  const { cartAction, id } = button.dataset;
  if (cartAction === 'increase') changeQuantity(id, 1);
  if (cartAction === 'decrease') changeQuantity(id, -1);
  if (cartAction === 'remove') removeFromCart(id);
});

document.querySelector('#checkout-button').addEventListener('click', () => {
  showToast('Boutique de démonstration : aucun paiement ne sera débité.');
});

document.querySelector('#modal-close').addEventListener('click', () => productModal.close());
document.querySelector('#modal-add').addEventListener('click', () => {
  if (!activeProductId) return;
  addToCart(activeProductId);
  productModal.close();
  openCart();
});

productModal.addEventListener('click', event => {
  if (event.target === productModal) productModal.close();
});

productModal.addEventListener('close', syncBodyLock);

menuToggle.addEventListener('click', () => {
  setMenu(menuToggle.getAttribute('aria-expanded') !== 'true');
});

navLinks.querySelectorAll('a').forEach(link => {
  link.addEventListener('click', () => setMenu(false));
});

document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && cartDrawer.classList.contains('is-open')) closeCart();
  if (event.key === 'Escape' && navLinks.classList.contains('is-open')) {
    setMenu(false);
    menuToggle.focus();
  }
  trapCartFocus(event);
});

document.querySelectorAll('.faq-list details').forEach(detail => {
  detail.addEventListener('toggle', () => {
    if (!detail.open) return;
    document.querySelectorAll('.faq-list details').forEach(other => {
      if (other !== detail) other.open = false;
    });
  });
});

const newsletterForm = document.querySelector('#newsletter-form');
const newsletterEmail = document.querySelector('#newsletter-email');
const newsletterMessage = document.querySelector('#newsletter-message');

newsletterForm.addEventListener('submit', event => {
  event.preventDefault();
  if (!newsletterEmail.value.trim() || !newsletterEmail.validity.valid) {
    newsletterMessage.textContent = 'Veuillez saisir une adresse e-mail valide.';
    newsletterMessage.classList.add('is-error');
    newsletterEmail.focus();
    return;
  }
  newsletterMessage.classList.remove('is-error');
  newsletterMessage.textContent = 'Merci ! Ceci est une démo : aucune donnée n’a été envoyée.';
  newsletterForm.reset();
});

newsletterEmail.addEventListener('input', () => {
  newsletterMessage.textContent = '';
  newsletterMessage.classList.remove('is-error');
});

const revealElements = document.querySelectorAll('[data-reveal]');
if (reducedMotion.matches || !('IntersectionObserver' in window)) {
  revealElements.forEach(element => element.classList.add('is-visible'));
} else {
  const revealObserver = new IntersectionObserver(entries => {
    entries.forEach(entry => {
      if (!entry.isIntersecting) return;
      entry.target.classList.add('is-visible');
      revealObserver.unobserve(entry.target);
    });
  }, { threshold: 0.1, rootMargin: '0px 0px -35px' });
  revealElements.forEach((element, index) => {
    element.style.transitionDelay = `${(index % 3) * 70}ms`;
    revealObserver.observe(element);
  });
}

const counters = document.querySelectorAll('[data-counter]');

function animateCounter(element) {
  const target = Number(element.dataset.counter);
  const suffix = element.dataset.suffix || '';
  if (reducedMotion.matches) {
    element.textContent = `${target}${suffix}`;
    return;
  }
  const start = performance.now();
  const duration = 1300;
  const update = now => {
    const progress = Math.min((now - start) / duration, 1);
    const eased = 1 - Math.pow(1 - progress, 3);
    element.textContent = `${Math.round(target * eased)}${suffix}`;
    if (progress < 1) requestAnimationFrame(update);
  };
  requestAnimationFrame(update);
}

if ('IntersectionObserver' in window) {
  const counterObserver = new IntersectionObserver(entries => {
    entries.forEach(entry => {
      if (!entry.isIntersecting) return;
      animateCounter(entry.target);
      counterObserver.unobserve(entry.target);
    });
  }, { threshold: 0.6 });
  counters.forEach(counter => counterObserver.observe(counter));
}

const siteHeader = document.querySelector('#site-header');
const updateHeader = () => siteHeader.classList.toggle('is-scrolled', window.scrollY > 12);
window.addEventListener('scroll', updateHeader, { passive: true });
updateHeader();

if (!reducedMotion.matches && window.matchMedia('(pointer: fine)').matches) {
  let pointerFrame = null;
  window.addEventListener('pointermove', event => {
    if (pointerFrame) return;
    pointerFrame = requestAnimationFrame(() => {
      document.documentElement.style.setProperty('--pointer-x', `${event.clientX}px`);
      document.documentElement.style.setProperty('--pointer-y', `${event.clientY}px`);
      pointerFrame = null;
    });
  }, { passive: true });
}

document.querySelector('#current-year').textContent = new Date().getFullYear();
cartDrawer.inert = true;
renderCart();
