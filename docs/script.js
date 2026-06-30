document.addEventListener("DOMContentLoaded", function () {
  const revealElements = document.querySelectorAll(".reveal");

  const revealObserver = new IntersectionObserver(
    function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add("active");
        }
      });
    },
    {
      threshold: 0.12
    }
  );

  revealElements.forEach(function (element) {
    revealObserver.observe(element);
  });

  const navbar = document.querySelector(".ms-nav");

  window.addEventListener("scroll", function () {
    if (!navbar) return;

    if (window.scrollY > 40) {
      navbar.classList.add("scrolled");
    } else {
      navbar.classList.remove("scrolled");
    }
  });

  const deviceCard = document.querySelector(".ms-device-card");

  if (deviceCard) {
    document.addEventListener("mousemove", function (event) {
      const x = (event.clientX / window.innerWidth - 0.5) * 10;
      const y = (event.clientY / window.innerHeight - 0.5) * 10;

      deviceCard.style.animation = "none";
      deviceCard.style.transform =
        "translateY(-10px) rotateX(" + -y + "deg) rotateY(" + x + "deg)";
    });

    document.addEventListener("mouseleave", function () {
      deviceCard.style.transform = "";
      deviceCard.style.animation = "deviceFloat 5s ease-in-out infinite";
    });
  }

  const counters = document.querySelectorAll(".counter");
  let counterStarted = false;

  function startCounters() {
    if (counterStarted || counters.length === 0) return;

    const firstCounter = counters[0];
    const rect = firstCounter.getBoundingClientRect();

    if (rect.top < window.innerHeight && rect.bottom >= 0) {
      counterStarted = true;

      counters.forEach(function (counter) {
        const target = Number(counter.getAttribute("data-target"));
        const suffix = counter.getAttribute("data-suffix") || "";
        let current = 0;
        const steps = 45;
        const increment = target / steps;

        const timer = setInterval(function () {
          current += increment;

          if (current >= target) {
            counter.textContent = target + suffix;
            clearInterval(timer);
          } else {
            if (target % 1 !== 0) {
              counter.textContent = current.toFixed(1) + suffix;
            } else {
              counter.textContent = Math.floor(current) + suffix;
            }
          }
        }, 28);
      });
    }
  }

  window.addEventListener("scroll", startCounters);
  startCounters();

  const liveCanvases = document.querySelectorAll(".ms-live-bg");

  liveCanvases.forEach(function (canvas, index) {
    createLiveBackground(canvas, index);
  });

  function createLiveBackground(canvas, sectionIndex) {
    const section = canvas.parentElement;
    const ctx = canvas.getContext("2d");

    let width = 0;
    let height = 0;
    let dpr = 1;
    let particles = [];
    let crosses = [];
    let pulses = [];
    let scanLines = [];
    let time = Math.random() * 1000;

    function random(min, max) {
      return Math.random() * (max - min) + min;
    }

    function resizeCanvas() {
      const rect = section.getBoundingClientRect();

      width = Math.max(1, Math.floor(rect.width));
      height = Math.max(1, Math.floor(rect.height));
      dpr = Math.min(window.devicePixelRatio || 1, 2);

      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      canvas.style.width = width + "px";
      canvas.style.height = height + "px";

      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

      createParticles();
      createCrosses();
      createScanLines();
    }

    function createParticles() {
      const count = Math.min(90, Math.max(34, Math.floor((width * height) / 22000)));
      particles = [];

      for (let i = 0; i < count; i++) {
        particles.push({
          x: random(0, width),
          y: random(0, height),
          radius: random(1.2, 3.2),
          vx: random(-0.22, 0.22),
          vy: random(-0.18, 0.18),
          alpha: random(0.22, 0.62),
          pulse: random(0, Math.PI * 2)
        });
      }
    }

    function createCrosses() {
      const count = Math.min(18, Math.max(7, Math.floor((width * height) / 105000)));
      crosses = [];

      for (let i = 0; i < count; i++) {
        crosses.push({
          x: random(0, width),
          y: random(0, height),
          size: random(6, 13),
          vx: random(-0.12, 0.12),
          vy: random(-0.10, 0.10),
          alpha: random(0.10, 0.26),
          rotation: random(0, Math.PI),
          spin: random(-0.003, 0.003)
        });
      }
    }

    function createScanLines() {
      scanLines = [];

      for (let i = 0; i < 3; i++) {
        scanLines.push({
          x: random(0, width),
          speed: random(0.35, 0.85),
          alpha: random(0.05, 0.13),
          width: random(80, 160)
        });
      }
    }

    function isVisible() {
      const rect = section.getBoundingClientRect();
      return rect.bottom > 0 && rect.top < window.innerHeight;
    }

    function addPulse() {
      pulses.push({
        x: random(width * 0.12, width * 0.88),
        y: random(height * 0.16, height * 0.84),
        radius: 0,
        maxRadius: random(45, 105),
        alpha: random(0.22, 0.42),
        speed: random(0.75, 1.45)
      });
    }

    function drawScanLines() {
      scanLines.forEach(function (line) {
        line.x += line.speed;

        if (line.x > width + line.width) {
          line.x = -line.width;
        }

        const gradient = ctx.createLinearGradient(line.x - line.width, 0, line.x, 0);
        gradient.addColorStop(0, "rgba(118, 228, 198, 0)");
        gradient.addColorStop(0.5, "rgba(118, 228, 198, " + line.alpha + ")");
        gradient.addColorStop(1, "rgba(118, 228, 198, 0)");

        ctx.fillStyle = gradient;
        ctx.fillRect(line.x - line.width, 0, line.width, height);
      });
    }

    function drawConnections() {
      for (let i = 0; i < particles.length; i++) {
        for (let j = i + 1; j < particles.length; j++) {
          const a = particles[i];
          const b = particles[j];

          const dx = a.x - b.x;
          const dy = a.y - b.y;
          const distance = Math.sqrt(dx * dx + dy * dy);

          if (distance < 120) {
            const opacity = (1 - distance / 120) * 0.16;

            ctx.beginPath();
            ctx.moveTo(a.x, a.y);
            ctx.lineTo(b.x, b.y);
            ctx.strokeStyle = "rgba(255, 210, 202, " + opacity + ")";
            ctx.lineWidth = 1;
            ctx.stroke();
          }
        }
      }
    }

    function drawParticles() {
      particles.forEach(function (particle) {
        particle.x += particle.vx;
        particle.y += particle.vy;
        particle.pulse += 0.03;

        if (particle.x < -20) particle.x = width + 20;
        if (particle.x > width + 20) particle.x = -20;
        if (particle.y < -20) particle.y = height + 20;
        if (particle.y > height + 20) particle.y = -20;

        const alpha = particle.alpha + Math.sin(particle.pulse) * 0.16;

        ctx.beginPath();
        ctx.arc(particle.x, particle.y, particle.radius, 0, Math.PI * 2);
        ctx.fillStyle = "rgba(255, 210, 202, " + Math.max(alpha, 0.05) + ")";
        ctx.shadowBlur = 12;
        ctx.shadowColor = "rgba(255, 155, 143, 0.55)";
        ctx.fill();
        ctx.shadowBlur = 0;
      });
    }

    function drawCrosses() {
      crosses.forEach(function (cross) {
        cross.x += cross.vx;
        cross.y += cross.vy;
        cross.rotation += cross.spin;

        if (cross.x < -30) cross.x = width + 30;
        if (cross.x > width + 30) cross.x = -30;
        if (cross.y < -30) cross.y = height + 30;
        if (cross.y > height + 30) cross.y = -30;

        ctx.save();
        ctx.translate(cross.x, cross.y);
        ctx.rotate(cross.rotation);

        ctx.beginPath();
        ctx.moveTo(-cross.size, 0);
        ctx.lineTo(cross.size, 0);
        ctx.moveTo(0, -cross.size);
        ctx.lineTo(0, cross.size);

        ctx.strokeStyle = "rgba(255, 210, 202, " + cross.alpha + ")";
        ctx.lineWidth = 2.2;
        ctx.lineCap = "round";
        ctx.shadowBlur = 10;
        ctx.shadowColor = "rgba(255, 155, 143, 0.45)";
        ctx.stroke();

        ctx.restore();
        ctx.shadowBlur = 0;
      });
    }

    function drawPulseRings() {
      for (let i = pulses.length - 1; i >= 0; i--) {
        const pulse = pulses[i];

        pulse.radius += pulse.speed;
        pulse.alpha -= 0.003;

        ctx.beginPath();
        ctx.arc(pulse.x, pulse.y, pulse.radius, 0, Math.PI * 2);
        ctx.strokeStyle = "rgba(118, 228, 198, " + Math.max(pulse.alpha, 0) + ")";
        ctx.lineWidth = 1.6;
        ctx.shadowBlur = 18;
        ctx.shadowColor = "rgba(118, 228, 198, 0.45)";
        ctx.stroke();
        ctx.shadowBlur = 0;

        if (pulse.radius > pulse.maxRadius || pulse.alpha <= 0) {
          pulses.splice(i, 1);
        }
      }
    }

    function drawFloatingWave() {
      const baseY = height * 0.78 + Math.sin(time * 0.012 + sectionIndex) * 12;

      ctx.beginPath();

      for (let x = 0; x <= width; x += 14) {
        const y =
          baseY +
          Math.sin(x * 0.018 + time * 0.018) * 8 +
          Math.sin(x * 0.052 + time * 0.012) * 3;

        if (x === 0) {
          ctx.moveTo(x, y);
        } else {
          ctx.lineTo(x, y);
        }
      }

      ctx.strokeStyle = "rgba(255, 210, 202, 0.13)";
      ctx.lineWidth = 1.3;
      ctx.shadowBlur = 8;
      ctx.shadowColor = "rgba(255, 155, 143, 0.25)";
      ctx.stroke();
      ctx.shadowBlur = 0;
    }

    function animate() {
      requestAnimationFrame(animate);

      if (!isVisible()) {
        return;
      }

      time += 1;

      ctx.clearRect(0, 0, width, height);

      if (Math.random() < 0.055 && pulses.length < 12) {
        addPulse();
      }

      drawScanLines();
      drawConnections();
      drawParticles();
      drawCrosses();
      drawPulseRings();
      drawFloatingWave();
    }

    resizeCanvas();
    animate();

    if ("ResizeObserver" in window) {
      const resizeObserver = new ResizeObserver(function () {
        resizeCanvas();
      });

      resizeObserver.observe(section);
    } else {
      window.addEventListener("resize", resizeCanvas);
    }
  }
});