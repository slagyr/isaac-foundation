(ns isaac.foundation.nil-message-sites-spec
  "Every catch that logs a caught Throwable must name its class: a Throwable's
   message can be nil (bare NPE under bb, ConnectException wrapping
   UnresolvedAddressException, StackOverflowError, (ex-info nil {}))."
  (:require
    [isaac.foundation.component.factory :as component-factory]
    [isaac.foundation.component.protocol :as protocol]
    [isaac.foundation.component.runtime :as runtime]
    [isaac.foundation.component.supervisor :as supervisor]
    [isaac.foundation.config.configurator :as configurator]
    [isaac.foundation.logger :as log]
    [isaac.foundation.module.berths :as berths]
    [isaac.foundation.module.classpath :as classpath]
    [isaac.foundation.module.lifecycle :as lifecycle]
    [isaac.foundation.module.loader :as module-loader]
    [isaac.foundation.module.protocol :as module]
    [isaac.foundation.spec-helper :as helper]
    [speclj.core :refer [describe it should-not-be-nil should=]])
  (:import
    (java.time Instant)))

(defn- silent-failure [& _]
  (throw (java.net.ConnectException.)))

(defn- logged [event]
  (first (filter #(= event (:event %)) @log/captured-logs)))

(defn- should-name-class [event]
  (let [entry (logged event)]
    (should-not-be-nil entry)
    (should= "java.net.ConnectException" (:ex-class entry))
    (should= false (contains? entry :error-message))
    (should= "class java.net.ConnectException" (:error entry))
    entry))

(def ^:private silent-component
  (reify
    protocol/Component (start [_]) (stop [_] (silent-failure))
    protocol/Supervised (alive? [_] (silent-failure))))

(describe "nil-message log sites"

  (helper/with-captured-logs)

  (it "module/add-libs-failed names the class"
    (with-redefs [requiring-resolve                       (fn [sym] (when (= 'clojure.repl.deps/add-libs sym) silent-failure))
                  classpath/ensure-dynamic-classloader!   (constantly nil)]
      (classpath/add-deps-once! {'silent/lib {:mvn/version "1.0"}}))
    (should-name-class :module/add-libs-failed))

  (it "module/activation-failed (berth factory) names the class, in the log and the error row"
    (let [index {:marigold.silent {:manifest {:silent.berth/entries [{:name "quiet"}]}}}
          rows  (with-redefs [lifecycle/resolve-symbol! (constantly silent-failure)]
                  (#'berths/process-manifest-berth! index :silent.berth/entries
                                                    {:schema {:type :seq :spec {:factory 'silent/factory}}}))]
      (should= "class java.net.ConnectException" (:error (should-name-class :module/activation-failed)))
      (should= "class java.net.ConnectException" (:value (first rows)))))

  (it "module/activation-failed (bootstrap) names the class"
    (let [index {:marigold.silent {:manifest {:bootstrap 'silent/bootstrap}}}]
      (with-redefs [lifecycle/call-bootstrap! silent-failure]
        (try (lifecycle/activate! :marigold.silent index)
             (catch clojure.lang.ExceptionInfo _ nil))))
    (should= "class java.net.ConnectException" (:error (should-name-class :module/activation-failed))))

  (it "module/unload-failed names the class"
    (with-redefs [module/run-unload! silent-failure]
      (#'lifecycle/rollback-loaded-modules! [{:id :marigold.silent :instance :unused}]))
    (should-name-class :module/unload-failed))

  (it "config.component/factory-unresolved names the class"
    (let [index {:marigold.silent {:manifest {:isaac.config/component {:quiet {:factory 'silent/factory}}}}}]
      (with-redefs [requiring-resolve silent-failure]
        (configurator/declared-registries index)))
    (should-name-class :config.component/factory-unresolved))

  (it "component/supervise-failed names the class"
    (supervisor/supervise-once! [{:id :quiet :instance silent-component}] (Instant/now))
    (should-name-class :component/supervise-failed))

  (it "component/supervisor-loop-error names the class"
    (let [seen (promise)
          original-log log/log*]
      (try
        (with-redefs [log/log* (fn [level event file line & context]
                                 (apply original-log level event file line context)
                                 (when (= :component/supervisor-loop-error event)
                                   (deliver seen true)))]
          (supervisor/start! silent-failure 5)
          (should= true (deref seen 2000 false)))
        (finally (supervisor/stop!))))
    (should-name-class :component/supervisor-loop-error))

  (it "module/activation-failed (component require) names the class"
    (let [index {:marigold.silent {:manifest {:isaac/component {:silent/component {:namespace 'silent.component}}}}}]
      (with-redefs [module-loader/activate! (constantly nil)
                    require                 silent-failure]
        (#'component-factory/ensure-impl! index :silent/component)))
    (should= "class java.net.ConnectException" (:error (should-name-class :module/activation-failed))))

  (it "component/stop-failed names the class"
    (reset! @#'runtime/started* [{:id :quiet :instance silent-component :module-id :marigold.silent}])
    (runtime/stop-all!)
    (should-name-class :component/stop-failed)))
