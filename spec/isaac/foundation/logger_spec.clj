(ns isaac.foundation.logger-spec
  (:require
    [clojure.edn :as edn]
    [clojure.string :as str]
    [isaac.foundation.log.file :as lfile]
    [isaac.foundation.log.output :as log-output]
    [isaac.foundation.logger :as sut]
    [isaac.foundation.fs :as fs]
    [isaac.foundation.nexus :as nexus]
    [speclj.core :refer :all]))

(def test-log "/tmp/isaac-test.log")

(defn- read-entries []
  (when (fs/exists? (fs/instance) test-log)
    (let [lines (remove str/blank? (str/split-lines (fs/slurp (fs/instance) test-log)))]
      (mapv edn/read-string lines))))

(describe "Logger"

  (around [it]
    (nexus/-with-nested-nexus {:fs (fs/mem-fs)}
      (it)))

  (before (lfile/clear-sink-config!)
          (fs/spit (fs/instance) test-log "")
          (sut/set-level! :debug)
          (sut/set-output! :file)
          (sut/clear-entries!)
          (sut/set-log-file! test-log))
  (after  (lfile/clear-sink-config!)
          (sut/set-output! :stderr)
          (sut/clear-entries!)
          (sut/set-log-file! nil))

  ;; region ----- Writing Entries -----

  (describe "log entry format"

    (it "writes a single EDN line per log call"
      (sut/info :test/hello)
      (let [lines (str/split-lines (fs/slurp (fs/instance) test-log))]
        (should= 1 (count lines))))

    (it "writes a single EDN line when logging a serialized throwable"
      (let [error (ex-info "connection reset"
                           {:phase :read}
                           (ex-info "Output closed" {}))]
        (sut/error :test/throwable :throwable (sut/single-line-throwable error))
        (let [lines (str/split-lines (fs/slurp (fs/instance) test-log))]
          (should= 1 (count lines))
          (let [entry (edn/read-string (first lines))]
            (should (map? (:throwable entry)))
            (should (str/includes? (:stacktrace (:throwable entry)) "Output closed"))
            (should-not (str/includes? (:stacktrace (:throwable entry)) "\n"))))))

    (it "normalizes raw throwables to single-line maps on disk"
      (let [error (ex-info "Output closed" {})]
        (sut/error :ws/error :throwable error)
        (let [lines (str/split-lines (fs/slurp (fs/instance) test-log))]
          (should= 1 (count lines))
          (let [entry (edn/read-string (first lines))]
            (should= "Output closed" (:message (:throwable entry)))
            (should (str/includes? (:stacktrace (:throwable entry)) "Output closed"))
            (should-not (str/includes? (:stacktrace (:throwable entry)) "\n"))))))

    (it "each entry is a readable EDN map"
      (sut/info :test/hello :value 42)
      (let [entry (first (read-entries))]
        (should (map? entry))
        (should= :test/hello (:event entry))
        (should= 42 (:value entry))))

    (it "includes an ISO-8601 UTC timestamp string"
      (sut/info :test/ts)
      (let [entry (first (read-entries))]
        (should (string? (:ts entry)))
        (should (re-matches #"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d+)?Z" (:ts entry)))))

    (it "writes :ts, :level, :event as the first three keys in the output line"
      (sut/info :test/order :extra "data")
      (let [line (first (str/split-lines (fs/slurp (fs/instance) test-log)))]
        (should (re-find #"^\{:ts \"[^\"]+\",? :level :[^,]+,? :event :[^ ,]+" line))))

    (it "preserves :ts :level :event ordering for entries with more than 8 context fields"
      (sut/info :test/many-keys
                :field-a "a"
                :field-b "b"
                :field-c "c"
                :field-d "d"
                :field-e "e"
                :field-f "f"
                :field-g "g")
      (let [line (first (str/split-lines (fs/slurp (fs/instance) test-log)))]
        (should (re-find #"^\{:ts \"[^\"]+\",? :level :[^,]+,? :event :[^ ,]+" line))))

    (it "includes the log level"
      (sut/warn :test/level)
      (let [entry (first (read-entries))]
        (should= :warn (:level entry))))

    (it "includes the source file"
      (sut/info :test/file)
      (let [entry (first (read-entries))]
        (should (string? (:file entry)))
        (should (str/ends-with? (:file entry) ".clj"))))

    (it "normalizes absolute source file paths to workspace-relative paths"
      (let [cwd   (System/getProperty "user.dir")
            entry (@#'sut/build-entry :info :test/file {}
                                      (str cwd "/src/isaac/foundation/logger.clj")
                                      42)]
        (should= "src/isaac/foundation/logger.clj" (:file entry))))

    (it "normalizes classpath-style source paths to stable repo-relative paths"
      (let [entry (@#'sut/build-entry :info :test/file {} "isaac/foundation/logger.clj" 42)]
        (should= "src/isaac/foundation/logger.clj" (:file entry))))

    (it "preserves already normalized source file paths"
      (let [entry (@#'sut/build-entry :info :test/file {} "spec/isaac/foundation/logger_spec.clj" 42)]
        (should= "spec/isaac/foundation/logger_spec.clj" (:file entry))))

    (it "includes the source line"
      (sut/info :test/line)
      (let [entry (first (read-entries))]
        (should (number? (:line entry)))
        (should (> (:line entry) 0))))

    (it "appends multiple entries without overwriting"
      (sut/info :test/first)
      (sut/info :test/second)
      (let [entries (read-entries)]
        (should= 2 (count entries))
        (should= :test/first  (:event (first entries)))
        (should= :test/second (:event (second entries))))))

  ;; endregion ^^^^^ Writing Entries ^^^^^

  ;; region ----- Level Macros -----

  (describe "level macros"

    (it "error logs with :error level"
      (sut/error :test/e)
      (should= :error (:level (first (read-entries)))))

    (it "warn logs with :warn level"
      (sut/warn :test/w)
      (should= :warn (:level (first (read-entries)))))

    (it "report logs with :report level"
      (sut/report :test/r)
      (should= :report (:level (first (read-entries)))))

    (it "info logs with :info level"
      (sut/info :test/i)
      (should= :info (:level (first (read-entries)))))

    (it "debug logs with :debug level"
      (sut/debug :test/d)
      (should= :debug (:level (first (read-entries))))))

  ;; endregion ^^^^^ Level Macros ^^^^^

  ;; region ----- Level Filtering -----

  (describe "level filtering"

    (it "honors a level configured through the logging output path"
      (log-output/apply-cli! "/tmp/isaac-test" {:logging {:level :warn}})
      (should (sut/enabled? :warn))
      (should-not (sut/enabled? :info)))

    (it "logs entries at or above the configured level"
      (sut/set-level! :warn)
      (sut/error :test/err)
      (sut/warn :test/wrn)
      (sut/info :test/inf)
      (let [entries (read-entries)]
        (should= 2 (count entries))
        (should= #{:error :warn} (set (map :level entries)))))

    (it "logs nothing when level is above all entries"
      (sut/set-level! :error)
      (sut/warn :test/w)
      (sut/info :test/i)
      (sut/debug :test/d)
      (should= 0 (count (read-entries))))

    (it "logs all entries when level is :debug"
      (sut/set-level! :debug)
      (sut/error :test/e)
      (sut/warn :test/w)
      (sut/report :test/r)
      (sut/info :test/i)
      (sut/debug :test/d)
      (should= 5 (count (read-entries))))

    (it "includes :report level as lowest"
      (sut/set-level! :report)
      (sut/error :test/e)
      (sut/warn :test/w)
      (sut/report :test/r)
      (sut/info :test/i)
      (sut/debug :test/d)
      (let [entries (read-entries)]
        (should= 1 (count entries))
        (should= #{:report} (set (map :level entries))))))

  ;; endregion ^^^^^ Level Filtering ^^^^^

  (describe "stdout output"

    (it "writes a single EDN line to *out*"
      (let [sw (java.io.StringWriter.)]
        (binding [*out* sw]
          (sut/set-output! :stdout)
          (sut/info :test/stdout))
        (should (str/includes? (.toString sw) ":test/stdout"))
        (should= 0 (count (read-entries))))))

  ;; region ----- Memory Output -----

  (describe "memory output"

    (before (sut/set-output! :memory))

    (it "stores entries in memory instead of file"
      (sut/info :test/mem)
      (should= 0 (count (read-entries)))
      (should= 1 (count (sut/get-entries))))

    (it "get-entries returns all accumulated entries"
      (sut/info :test/one)
      (sut/info :test/two)
      (should= 2 (count (sut/get-entries))))

    (it "clear-entries! empties the in-memory log"
      (sut/info :test/x)
      (sut/clear-entries!)
      (should= 0 (count (sut/get-entries))))

    (it "entries include level and event"
      (sut/error :test/fail)
      (let [entry (first (sut/get-entries))]
        (should= :error (:level entry))
        (should= :test/fail (:event entry))))

    (it "with an active server sink, also writes the durable file"
      (let [root "/state"]
        (fs/mkdirs (fs/instance) (str root "/logs"))
        (lfile/configure-server-sink! root {:tz "UTC"})
        (sut/info :test/server-sink)
        (should= 1 (count (sut/get-entries)))
        (should (fs/exists? (fs/instance) (lfile/server-log-path root))))))

  ;; endregion ^^^^^ Memory Output ^^^^^

  (describe "error-text"

    (it "is the message when there is one"
      (should= "refused" (sut/error-text (java.net.ConnectException. "refused"))))

    (it "is the class when the message is nil"
      (should= "class java.lang.NullPointerException" (sut/error-text (NullPointerException.)))))

  (describe "site-ex-context"

    (it "names the exception by its full class name, like isaac-agent's :ex-class"
      (should= {:ex-class "java.net.ConnectException" :module "m"}
               (sut/site-ex-context (java.net.ConnectException.) :module "m"))))

  )
