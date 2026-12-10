(ns isaac.foundation.component.fixture.widget
  (:require
    [isaac.foundation.component.factory :as factory]
    [isaac.foundation.component.fixture.events :as events]
    [isaac.foundation.component.protocol :as protocol]))

(defonce ^:private fail-on-stop? (atom false))

(defn fail-on-stop! []
  (reset! fail-on-stop? true))

(defn reset! []
  (clojure.core/reset! fail-on-stop? false))

(defn- component []
  (reify protocol/Component
    (start [_]
      (events/record! :widget :start))
    (stop [_]
      (events/record! :widget :stop)
      (when @fail-on-stop?
        (throw (IllegalStateException.))))))

(defmethod factory/create :widget [_ _ctx]
  (component))