// Formats <time datetime="...ISO..."> elements with the visitor's local timezone,
// falling back to the server-rendered text if the Date is invalid.
(function () {
  "use strict";
  var fmt = new Intl.DateTimeFormat(undefined, {
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit"
  });
  // Exposed so content added later (e.g. the feed's Load more) can be formatted too
  window.formatLocalDates = function (root) {
    root.querySelectorAll("time[datetime]").forEach(function (el) {
      var d = new Date(el.getAttribute("datetime"));
      if (!isNaN(d.getTime())) {
        el.textContent = fmt.format(d);
      }
    });
  };
  window.formatLocalDates(document);
})();
