(() => {
  const copyBtn = document.getElementById("copy-sha256-btn");
  const hashEl = document.getElementById("sha256-value");

  if (copyBtn && hashEl) {
    let resetTimer = null;

    const markCopied = () => {
      copyBtn.textContent = "Tersalin";
      copyBtn.classList.add("is-copied");
      clearTimeout(resetTimer);
      resetTimer = setTimeout(() => {
        copyBtn.textContent = "Salin";
        copyBtn.classList.remove("is-copied");
      }, 2000);
    };

    copyBtn.addEventListener("click", async () => {
      const text = hashEl.textContent.trim();
      try {
        if (navigator.clipboard && window.isSecureContext) {
          await navigator.clipboard.writeText(text);
        } else {
          const area = document.createElement("textarea");
          area.value = text;
          area.setAttribute("readonly", "");
          area.style.position = "fixed";
          area.style.opacity = "0";
          document.body.appendChild(area);
          area.select();
          document.execCommand("copy");
          document.body.removeChild(area);
        }
        markCopied();
      } catch {
        copyBtn.textContent = "Gagal";
      }
    });
  }

  const dialog = document.getElementById("changelog-dialog");
  const openBtn = document.getElementById("open-changelog-btn");
  const closeBtn = document.getElementById("close-changelog-btn");

  if (dialog && openBtn && closeBtn && typeof dialog.showModal === "function") {
    openBtn.addEventListener("click", () => dialog.showModal());
    closeBtn.addEventListener("click", () => dialog.close());
    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) {
        dialog.close();
      }
    });
  }
})();
