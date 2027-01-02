(ns marigold.longwave
  "Fixture consumer module shared by manifest-only and config-berth tests."
  (:require
    [isaac.foundation.cli.api :as cli-api]
    [isaac.foundation.reconfigurable :as reconfigurable]
    [isaac.foundation.module.protocol :as module]
    [marigold.bridge.comm :as bridge.comm]))

(defn create-module []
  (module/module))

(defmethod bridge.comm/create-comm-node! :longwave [path slice]
  {:type      :longwave
   :path      path
   :crew      (:crew slice)
   :helm/freq (:helm/freq slice)})

;; A Reconfigurable node: demonstrates that the berth engine delivers
;; lifecycle calls to nodes that opt in (and recreates the ones that
;; don't — see the plain :longwave map above).
(defrecord RelayStation [state*]
  reconfigurable/Reconfigurable
  (on-load [_ slice]
    (reset! state* {:slice slice :last-event :started}))
  (on-config-change! [_ _old new]
    (reset! state* {:slice new :last-event :changed}))
  (on-unload [_ _old]
    (reset! state* {:slice nil :last-event :stopped})))

(defmethod bridge.comm/create-comm-node! :relay-station [_path _slice]
  (->RelayStation (atom {})))

;; The same opt-in made with `extend`, after the engine has loaded.
(defrecord Lightship [state*])

(extend Lightship
  reconfigurable/Reconfigurable
  {:on-load           (fn [this slice] (reset! (:state* this) {:slice slice :last-event :started}))
   :on-config-change! (fn [this _old new] (reset! (:state* this) {:slice new :last-event :changed}))
   :on-unload         (fn [this _old] (reset! (:state* this) {:slice nil :last-event :stopped}))})

(defmethod bridge.comm/create-comm-node! :lightship [_path _slice]
  (->Lightship (atom {})))

(defn ping-handler [_request]
  {:status 200
   :body   "pong"})

(defmethod cli-api/run :longwave-ping
  [_id _opts]
  (println "pong")
  0)
