// Small progressive enhancements. Every page still works without this file.
(function () {
  "use strict";

  // Like buttons: send the like in the background instead of reloading the page.
  document.addEventListener("submit", function (event) {
    var form = event.target.closest("form[data-like]");
    if (!form || !window.fetch) return;
    event.preventDefault();

    var button = form.querySelector("button");
    var count = form.querySelector("[data-like-count]");
    fetch(form.action, { method: "POST", body: new FormData(form) })
      .then(function (response) {
        if (!response.ok || response.url.indexOf("/login") !== -1) throw new Error("like failed");
        var liked = button.getAttribute("aria-pressed") !== "true";
        button.setAttribute("aria-pressed", liked);
        count.textContent = Math.max(0, Number(count.textContent) + (liked ? 1 : -1));
        button.classList.remove("pop");
        void button.offsetWidth; // restart the animation
        if (liked) button.classList.add("pop");
      })
      .catch(function () {
        form.submit();
      });
  });

  // Feed "Load more": fetch the next page and put it where the button was.
  document.addEventListener("click", function (event) {
    var link = event.target.closest("[data-feed-more] a[data-url]");
    if (!link || !window.fetch) return;
    event.preventDefault();
    if (link.classList.contains("disabled")) return;
    link.classList.add("disabled");
    link.textContent = "Loading…";

    fetch(link.getAttribute("data-url"))
      .then(function (response) {
        if (!response.ok) throw new Error("load more failed");
        return response.text();
      })
      .then(function (html) {
        var page = document.createElement("template");
        page.innerHTML = html;
        if (window.formatLocalDates) window.formatLocalDates(page.content);
        link.closest("[data-feed-more]").replaceWith(page.content);
      })
      .catch(function () {
        window.location.href = link.href;
      });
  });

  // "Show more": reveal the next batch of a list's hidden items.
  document.addEventListener("click", function (event) {
    var button = event.target.closest("[data-more-for]");
    if (!button) return;
    var list = document.getElementById(button.getAttribute("data-more-for"));
    var step = Number(button.getAttribute("data-more-step"));
    var hidden = list.querySelectorAll(":scope > .more-hidden");
    for (var i = 0; i < Math.min(step, hidden.length); i++) hidden[i].classList.remove("more-hidden");
    var left = hidden.length - step;
    if (left > 0) button.textContent = "Show more (" + left + ")";
    else button.remove();
  });

  // Controls marked data-autosubmit (selects, checkboxes, filter chips) apply as soon as they change.
  document.addEventListener("change", function (event) {
    if (event.target.matches("[data-autosubmit]")) event.target.form.submit();
  });
})();
