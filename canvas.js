(() => {
  const canvas = document.querySelector('#nova-canvas');
  if (!(canvas instanceof HTMLCanvasElement)) return;

  const context = canvas.getContext('2d');
  const toggleButton = document.querySelector('#canvas-toggle');
  const pulseButton = document.querySelector('#canvas-pulse');
  const resetButton = document.querySelector('#canvas-reset');
  const status = document.querySelector('#canvas-status');

  if (!context) {
    toggleButton.disabled = true;
    pulseButton.disabled = true;
    resetButton.disabled = true;
    status.textContent = 'Le canvas n’est pas pris en charge par ce navigateur.';
    return;
  }

  const motionQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
  const products = [
    { name: 'NØVA', rgb: '198, 255, 74', speed: 0.055 },
    { name: 'LUMA', rgb: '103, 232, 249', speed: -0.045 },
    { name: 'MILO', rgb: '255, 138, 101', speed: 0.05 },
    { name: 'ORBIT', rgb: '183, 165, 255', speed: -0.06 },
    { name: 'FLORA', rgb: '125, 237, 160', speed: 0.042 },
    { name: 'PLI', rgb: '247, 207, 113', speed: -0.052 }
  ];
  const nodes = products.map((product, index) => ({
    ...product,
    index,
    baseAngle: -Math.PI / 2 + index * Math.PI / 3,
    angle: 0,
    x: 0,
    y: 0,
    offsetX: 0,
    offsetY: 0
  }));
  const particles = [];
  const pulses = [];
  const pointer = { x: 0, y: 0, active: false };
  const center = { x: 0, y: 0 };
  let seed = 41;
  let width = 1;
  let height = 1;
  let radiusX = 1;
  let radiusY = 1;
  let hubRadius = 52;
  let nodeRadius = 20;
  let compact = false;
  let time = 0;
  let lastFrame = 0;
  let lastPulse = -100;
  let frameId = null;
  let running = !motionQuery.matches;
  let reduced = motionQuery.matches;
  let inView = true;

  function random() {
    seed = seed * 16807 % 2147483647;
    return (seed - 1) / 2147483646;
  }

  for (let index = 0; index < 46; index += 1) {
    particles.push({
      x: random(),
      y: random(),
      size: 0.6 + random() * 1.5,
      phase: random() * Math.PI * 2,
      speed: 0.25 + random() * 0.65
    });
  }

  function clamp(value, minimum, maximum) {
    return Math.min(Math.max(value, minimum), maximum);
  }

  function rgba(rgb, alpha) {
    return `rgba(${rgb}, ${alpha})`;
  }

  function setStatus(message) {
    status.textContent = message;
  }

  function roundedRectPath(x, y, rectWidth, rectHeight, radius) {
    const safeRadius = Math.min(radius, rectWidth / 2, rectHeight / 2);
    context.beginPath();
    context.moveTo(x + safeRadius, y);
    context.lineTo(x + rectWidth - safeRadius, y);
    context.quadraticCurveTo(x + rectWidth, y, x + rectWidth, y + safeRadius);
    context.lineTo(x + rectWidth, y + rectHeight - safeRadius);
    context.quadraticCurveTo(x + rectWidth, y + rectHeight, x + rectWidth - safeRadius, y + rectHeight);
    context.lineTo(x + safeRadius, y + rectHeight);
    context.quadraticCurveTo(x, y + rectHeight, x, y + rectHeight - safeRadius);
    context.lineTo(x, y + safeRadius);
    context.quadraticCurveTo(x, y, x + safeRadius, y);
    context.closePath();
  }

  function updateControls() {
    toggleButton.disabled = reduced;
    toggleButton.textContent = reduced ? 'Mode statique' : running ? 'Pause' : 'Reprendre';
    toggleButton.setAttribute('aria-pressed', String(!reduced && !running));
    pulseButton.disabled = reduced || !running;
    canvas.dataset.state = reduced ? 'reduced' : running ? 'running' : 'paused';
  }

  function updateNodes(delta) {
    const ease = delta > 0 ? 1 - Math.pow(0.002, delta) : 0;
    nodes.forEach(node => {
      node.angle = node.baseAngle + time * node.speed;
      const baseX = center.x + Math.cos(node.angle) * radiusX;
      const baseY = center.y + Math.sin(node.angle) * radiusY;
      let targetX = 0;
      let targetY = 0;
      if (pointer.active && running && !reduced) {
        const dx = baseX - pointer.x;
        const dy = baseY - pointer.y;
        const distance = Math.hypot(dx, dy);
        const range = compact ? 100 : 150;
        if (distance > 0 && distance < range) {
          const force = (range - distance) / range * (compact ? 20 : 34);
          targetX = dx / distance * force;
          targetY = dy / distance * force;
        }
      }
      node.offsetX += (targetX - node.offsetX) * ease;
      node.offsetY += (targetY - node.offsetY) * ease;
      node.x = baseX + node.offsetX;
      node.y = baseY + node.offsetY;
    });
  }

  function drawGrid() {
    context.clearRect(0, 0, width, height);
    const gridSize = compact ? 36 : 48;
    context.save();
    context.lineWidth = 1;
    context.strokeStyle = 'rgba(198, 255, 74, 0.035)';
    context.beginPath();
    for (let x = 0; x <= width; x += gridSize) {
      context.moveTo(x, 0);
      context.lineTo(x, height);
    }
    for (let y = 0; y <= height; y += gridSize) {
      context.moveTo(0, y);
      context.lineTo(width, y);
    }
    context.stroke();
    const glow = context.createRadialGradient(center.x, center.y, 0, center.x, center.y, Math.max(width, height) * 0.62);
    glow.addColorStop(0, 'rgba(198, 255, 74, 0.055)');
    glow.addColorStop(0.45, 'rgba(198, 255, 74, 0.018)');
    glow.addColorStop(1, 'rgba(198, 255, 74, 0)');
    context.fillStyle = glow;
    context.fillRect(0, 0, width, height);
    context.restore();
  }

  function drawParticles() {
    context.save();
    particles.forEach(particle => {
      const x = particle.x * width + Math.sin(time * particle.speed + particle.phase) * 12;
      const y = (particle.y * height + time * particle.speed * 3) % height;
      const alpha = 0.1 + (Math.sin(time * 1.4 + particle.phase) + 1) * 0.09;
      context.fillStyle = `rgba(198, 255, 74, ${alpha})`;
      context.beginPath();
      context.arc(x, y, particle.size, 0, Math.PI * 2);
      context.fill();
    });
    context.restore();
  }

  function drawOrbits() {
    context.save();
    context.translate(center.x, center.y);
    [0.72, 1, 1.17].forEach((scale, index) => {
      context.beginPath();
      context.ellipse(0, 0, radiusX * scale, radiusY * scale, 0, 0, Math.PI * 2);
      context.setLineDash(index === 1 ? [4, 9] : [2, 12]);
      context.lineDashOffset = -time * (5 + index * 3);
      context.lineWidth = 1;
      context.strokeStyle = `rgba(198, 255, 74, ${0.07 + index * 0.025})`;
      context.stroke();
    });
    context.restore();
  }

  function drawConnections() {
    context.save();
    nodes.forEach((node, index) => {
      const next = nodes[(index + 1) % nodes.length];
      context.beginPath();
      context.moveTo(node.x, node.y);
      context.lineTo(next.x, next.y);
      context.setLineDash([]);
      context.lineWidth = 1;
      context.strokeStyle = 'rgba(198, 255, 74, 0.055)';
      context.stroke();

      const gradient = context.createLinearGradient(center.x, center.y, node.x, node.y);
      gradient.addColorStop(0, 'rgba(198, 255, 74, 0.08)');
      gradient.addColorStop(1, rgba(node.rgb, 0.38));
      context.beginPath();
      context.moveTo(center.x, center.y);
      context.lineTo(node.x, node.y);
      context.setLineDash([4, 8]);
      context.lineDashOffset = -time * 12;
      context.strokeStyle = gradient;
      context.lineWidth = 1.2;
      context.stroke();
    });
    context.restore();
  }

  function drawPulses() {
    context.save();
    pulses.forEach(pulse => {
      context.beginPath();
      context.arc(pulse.x, pulse.y, pulse.radius, 0, Math.PI * 2);
      context.setLineDash([]);
      context.lineWidth = 1.5;
      context.strokeStyle = rgba(pulse.rgb, pulse.life * 0.65);
      context.stroke();
      context.beginPath();
      context.arc(pulse.x, pulse.y, pulse.radius * 0.72, 0, Math.PI * 2);
      context.strokeStyle = rgba(pulse.rgb, pulse.life * 0.2);
      context.stroke();
    });
    context.restore();
  }

  function drawHub() {
    const glowRadius = hubRadius * (2.1 + Math.sin(time * 1.8) * 0.08);
    const glow = context.createRadialGradient(center.x, center.y, 0, center.x, center.y, glowRadius);
    glow.addColorStop(0, 'rgba(198, 255, 74, 0.2)');
    glow.addColorStop(0.45, 'rgba(198, 255, 74, 0.07)');
    glow.addColorStop(1, 'rgba(198, 255, 74, 0)');
    context.save();
    context.fillStyle = glow;
    context.beginPath();
    context.arc(center.x, center.y, glowRadius, 0, Math.PI * 2);
    context.fill();
    context.translate(center.x, center.y);
    context.rotate(time * 0.12);
    context.beginPath();
    context.arc(0, 0, hubRadius + 15, 0, Math.PI * 2);
    context.setLineDash([12, 9]);
    context.lineWidth = 1.2;
    context.strokeStyle = 'rgba(198, 255, 74, 0.38)';
    context.stroke();
    context.rotate(-time * 0.28);
    context.beginPath();
    context.arc(0, 0, hubRadius + 25, 0, Math.PI * 2);
    context.setLineDash([2, 10]);
    context.strokeStyle = 'rgba(198, 255, 74, 0.16)';
    context.stroke();
    context.restore();

    context.save();
    context.fillStyle = '#0d1711';
    context.beginPath();
    context.arc(center.x, center.y, hubRadius, 0, Math.PI * 2);
    context.fill();
    context.lineWidth = 1.5;
    context.strokeStyle = 'rgba(198, 255, 74, 0.72)';
    context.stroke();
    context.beginPath();
    context.arc(center.x, center.y, hubRadius - 8, 0, Math.PI * 2);
    context.setLineDash([3, 5]);
    context.lineDashOffset = time * 5;
    context.strokeStyle = 'rgba(198, 255, 74, 0.22)';
    context.stroke();
    context.setLineDash([]);
    context.fillStyle = '#eaffc7';
    context.font = `600 ${compact ? 13 : 16}px "Segoe UI", Arial, sans-serif`;
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.fillText('NØVA', center.x, center.y - 5);
    context.fillStyle = 'rgba(198, 255, 74, 0.72)';
    context.font = `500 ${compact ? 7 : 8}px Consolas, monospace`;
    context.fillText('OS · CORE', center.x, center.y + 13);
    context.restore();
  }

  function drawNode(node) {
    const sincePulse = time - lastPulse - node.index * 0.09;
    const flash = sincePulse >= 0 ? Math.max(0, 1 - sincePulse * 1.25) : 0;
    const radius = nodeRadius + flash * 4;
    const glowRadius = radius + 22 + flash * 18;
    const glow = context.createRadialGradient(node.x, node.y, 0, node.x, node.y, glowRadius);
    glow.addColorStop(0, rgba(node.rgb, 0.24 + flash * 0.35));
    glow.addColorStop(1, rgba(node.rgb, 0));
    context.save();
    context.fillStyle = glow;
    context.beginPath();
    context.arc(node.x, node.y, glowRadius, 0, Math.PI * 2);
    context.fill();
    context.fillStyle = '#0d1511';
    context.beginPath();
    context.arc(node.x, node.y, radius, 0, Math.PI * 2);
    context.fill();
    context.lineWidth = 1.4 + flash * 1.8;
    context.strokeStyle = rgba(node.rgb, 0.72 + flash * 0.28);
    context.stroke();
    context.fillStyle = rgba(node.rgb, 0.9);
    context.beginPath();
    context.arc(node.x, node.y, 4 + flash * 2, 0, Math.PI * 2);
    context.fill();

    const direction = Math.sin(node.angle) >= 0 ? 1 : -1;
    const fontSize = compact ? 9 : 10;
    context.font = `600 ${fontSize}px "Segoe UI", Arial, sans-serif`;
    const labelWidth = context.measureText(node.name).width + 18;
    const labelHeight = compact ? 20 : 23;
    const labelX = clamp(node.x, labelWidth / 2 + 8, width - labelWidth / 2 - 8);
    const labelY = clamp(node.y + direction * (radius + 22), labelHeight, height - labelHeight - 24);
    context.beginPath();
    context.moveTo(node.x, node.y + direction * radius);
    context.lineTo(labelX, labelY - direction * labelHeight / 2);
    context.setLineDash([]);
    context.lineWidth = 1;
    context.strokeStyle = rgba(node.rgb, 0.28);
    context.stroke();
    roundedRectPath(labelX - labelWidth / 2, labelY - labelHeight / 2, labelWidth, labelHeight, 6);
    context.fillStyle = 'rgba(8, 14, 11, 0.9)';
    context.fill();
    context.strokeStyle = rgba(node.rgb, 0.28 + flash * 0.5);
    context.stroke();
    context.fillStyle = rgba(node.rgb, 0.92);
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.fillText(node.name, labelX, labelY + 0.5);
    context.restore();
  }

  function render(delta = 0) {
    if (!width || !height) return;
    updateNodes(delta);
    drawGrid();
    drawParticles();
    drawOrbits();
    drawConnections();
    drawPulses();
    drawHub();
    nodes.forEach(drawNode);
    canvas.dataset.rendered = 'true';
  }

  function animate(now) {
    frameId = null;
    if (!running || reduced || !inView || document.hidden) return;
    const delta = Math.min((now - lastFrame) / 1000, 0.05);
    lastFrame = now;
    time += delta;
    pulses.forEach(pulse => {
      pulse.radius += delta * 155;
      pulse.life -= delta * 0.62;
    });
    for (let index = pulses.length - 1; index >= 0; index -= 1) {
      if (pulses[index].life <= 0) pulses.splice(index, 1);
    }
    render(delta);
    frameId = requestAnimationFrame(animate);
  }

  function start() {
    if (frameId !== null || !running || reduced || !inView || document.hidden) return;
    lastFrame = performance.now();
    frameId = requestAnimationFrame(animate);
  }

  function stop() {
    if (frameId !== null) cancelAnimationFrame(frameId);
    frameId = null;
  }

  function resize() {
    const bounds = canvas.getBoundingClientRect();
    width = Math.max(1, bounds.width);
    height = Math.max(1, bounds.height);
    compact = width < 600;
    const density = Math.min(window.devicePixelRatio || 1, 2);
    const pixelWidth = Math.round(width * density);
    const pixelHeight = Math.round(height * density);
    if (canvas.width !== pixelWidth || canvas.height !== pixelHeight) {
      canvas.width = pixelWidth;
      canvas.height = pixelHeight;
    }
    context.setTransform(density, 0, 0, density, 0, 0);
    center.x = width / 2;
    center.y = height * 0.48;
    radiusX = Math.min(width * (compact ? 0.34 : 0.36), compact ? 150 : 430);
    radiusY = Math.min(height * (compact ? 0.31 : 0.34), compact ? 146 : 180);
    hubRadius = compact ? 40 : 52;
    nodeRadius = compact ? 15 : 20;
    render();
  }

  function emitPulse(x, y, rgb = '198, 255, 74') {
    if (reduced) return;
    if (!running) {
      setStatus('Reprenez l’animation pour envoyer une impulsion.');
      return;
    }
    pulses.push({ x, y, rgb, radius: 8, life: 1 });
    lastPulse = time;
    setStatus('Impulsion envoyée · 6 nœuds synchronisés');
    render();
  }

  function canvasPoint(event) {
    const bounds = canvas.getBoundingClientRect();
    return { x: event.clientX - bounds.left, y: event.clientY - bounds.top };
  }

  toggleButton.addEventListener('click', () => {
    if (reduced) return;
    running = !running;
    updateControls();
    setStatus(running ? 'Animation reprise · système nominal' : 'Simulation en pause');
    if (running) start();
    else {
      stop();
      render();
    }
  });

  pulseButton.addEventListener('click', () => emitPulse(center.x, center.y));

  resetButton.addEventListener('click', () => {
    stop();
    time = 0;
    lastPulse = -100;
    pulses.length = 0;
    pointer.active = false;
    nodes.forEach(node => {
      node.offsetX = 0;
      node.offsetY = 0;
    });
    render();
    setStatus('Simulation réinitialisée · 6 nœuds connectés');
    start();
  });

  canvas.addEventListener('pointermove', event => {
    if (!running || reduced) return;
    const point = canvasPoint(event);
    pointer.x = point.x;
    pointer.y = point.y;
    pointer.active = true;
  }, { passive: true });

  canvas.addEventListener('pointerleave', () => {
    pointer.active = false;
  });

  canvas.addEventListener('pointerdown', event => {
    const point = canvasPoint(event);
    pointer.x = point.x;
    pointer.y = point.y;
    pointer.active = true;
    emitPulse(point.x, point.y);
  }, { passive: true });

  canvas.addEventListener('pointerup', event => {
    if (event.pointerType !== 'mouse') pointer.active = false;
  }, { passive: true });

  canvas.addEventListener('pointercancel', () => {
    pointer.active = false;
  });

  document.addEventListener('visibilitychange', () => {
    if (document.hidden) stop();
    else start();
  });

  const handleMotionChange = event => {
    reduced = event.matches;
    running = !reduced;
    pointer.active = false;
    pulses.length = 0;
    stop();
    updateControls();
    setStatus(reduced ? 'Mode statique · mouvement réduit activé' : 'Animation activée · système nominal');
    render();
    start();
  };

  if (typeof motionQuery.addEventListener === 'function') motionQuery.addEventListener('change', handleMotionChange);
  else motionQuery.addListener(handleMotionChange);

  if ('ResizeObserver' in window) {
    const resizeObserver = new ResizeObserver(resize);
    resizeObserver.observe(canvas);
  } else {
    window.addEventListener('resize', resize, { passive: true });
  }

  if ('IntersectionObserver' in window) {
    const visibilityObserver = new IntersectionObserver(entries => {
      entries.forEach(entry => {
        inView = entry.isIntersecting;
        if (inView) start();
        else stop();
      });
    }, { threshold: 0.05 });
    visibilityObserver.observe(canvas);
  }

  updateControls();
  if (reduced) setStatus('Mode statique · mouvement réduit activé');
  resize();
  start();
})();
