(ns bb.test-timeout
  "Shared test-suite timeout helpers for isaac module bb.edn tasks.
  Homed in isaac-foundation-test-support (deps/root spec-support) so
  every consumer can :require it without copy-paste (isaac-x5ru)."
  (:require
    [babashka.process :as process]
    [speclj.report.progress :as reporter]
    [speclj.reporting :as reporting]))

(def default-test-timeout-ms 300000)

(defn test-timeout-ms
  "Per-suite budget in ms. ISAAC_TEST_TIMEOUT_MS overrides the 300s default."
  []
  (let [raw (System/getenv "ISAAC_TEST_TIMEOUT_MS")]
    (or (when (and raw (re-matches #"\d+" raw)) (Long/parseLong raw))
        default-test-timeout-ms)))

(defn- timed-out! [label progress]
  (println (str label " timed out after " (test-timeout-ms) "ms"
                " (" (if progress
                        (str "approximately " @progress " passing examples (reporter pass events)")
                        "progress unavailable")
                "; override with ISAAC_TEST_TIMEOUT_MS)"))
  (System/exit 124))

(defn- handle-babashka-exit!
  "babashka turns System/exit into ExceptionInfo inside futures.
   Exit 0 means success — return without killing the parent task (e.g. ci).
   Non-zero exits propagate."
  [^java.util.concurrent.ExecutionException e]
  (let [cause (.getCause e)]
    (when (instance? clojure.lang.ExceptionInfo cause)
      (when-some [code (:babashka/exit (ex-data cause))]
        (if (zero? code)
          nil
          (System/exit code))))
    (throw cause)))

(defn- progress-writer [out progress]
  ;; Preserve stdout verbatim. Only Speclj pass callbacks advance progress.
  (proxy [java.io.Writer] []
    (write
      ([value] (.write out (str value)))
      ([value off len] (.write out (subs (str value) off (+ off len)))))
    (flush [] (.flush out))
    (close [] nil)))

(declare -counting-reporter)

(defn with-timeout!
  "Run f under the test-suite timeout. Exits 124 on timeout."
  [label f]
  (let [progress     (atom 0)
        out          (progress-writer *out* progress)
        new-reporter reporter/new-progress-reporter]
    (try
      (let [result (deref (future (binding [*out* out]
                                    (with-redefs [reporter/new-progress-reporter
                                                  (fn [] (-counting-reporter progress new-reporter))]
                                      (f))))
                          (test-timeout-ms) ::timeout)]
        (when (= result ::timeout)
          (timed-out! label progress))
        result)
      (catch java.util.concurrent.ExecutionException e
        (handle-babashka-exit! e)))))

(defn shell!
  "Run a subprocess under the test-suite timeout. Exits 124 on timeout."
  [label & cmd]
  (try
    (let [result (deref (future (apply process/shell cmd)) (test-timeout-ms) ::timeout)]
      (when (= result ::timeout)
        (timed-out! label nil))
      (when (pos? (:exit result))
        (System/exit (:exit result))))
    (catch java.util.concurrent.ExecutionException e
      (handle-babashka-exit! e))))

(defn -counting-reporter
  ([progress] (-counting-reporter progress reporter/new-progress-reporter))
  ([progress new-reporter]
   (let [delegate (new-reporter)]
    (reify reporting/Reporter
      (report-message [_ message] (reporting/report-message delegate message))
      (report-description [_ description] (reporting/report-description delegate description))
      (report-pass [_ result] (swap! progress inc) (reporting/report-pass delegate result))
      (report-pending [_ result] (reporting/report-pending delegate result))
      (report-fail [_ result] (reporting/report-fail delegate result))
      (report-error [_ exception] (reporting/report-error delegate exception))
      (report-runs [_ results] (reporting/report-runs delegate results))))))
