(ns isaac.foundation.config.cli-onload-spec
  (:require
    [isaac.foundation.fs :as fs]
    [isaac.foundation.main :as main]
    [isaac.foundation.module.discovery :as discovery]
    [isaac.foundation.module.lifecycle :as lifecycle]
    [isaac.foundation.module.protocol :as module]
    [isaac.foundation.nexus :as nexus]
    [isaac.foundation.startup.cache :as startup-cache]
    [speclj.core :refer :all]))

(def hook-loads (atom 0))

(defn observed-module []
  (module/module {:on-load (fn [_] (swap! hook-loads conj :loaded))}))

(describe "CLI module startup is observable"
  (it "runs a discovered module on-load before returning the version"
    (let [mem (fs/mem-fs)
          discover discovery/discover!
          original-reconcile lifecycle/reconcile-modules!]
      (reset! hook-loads [])
      (lifecycle/clear-activations!)
      (try
        (nexus/-with-nexus {:fs mem}
          (with-redefs [lifecycle/reconcile-modules! (fn [index]
                                                        (swap! hook-loads conj :reconcile)
                                                        (original-reconcile index))
                        startup-cache/fresh? (fn [& _] false)
                        discovery/discover!
                        (fn [config context]
                          (do
                            (swap! hook-loads conj :discovered)
                            (update (discover config context) :index
                                  assoc :marigold.observed
                                  {:coord {:local/root "."}
                                   :manifest {:factory 'isaac.foundation.config.cli-onload-spec/observed-module}})))]
            (binding [*out* (java.io.StringWriter.)
                      main/*extra-opts* {:fs mem :root "/v1la-hook-observed"}]
              (should= 0 (main/run ["--version"])))))
        (should= [:discovered :reconcile :loaded] @hook-loads)
        (finally
          (lifecycle/clear-activations!))))))
