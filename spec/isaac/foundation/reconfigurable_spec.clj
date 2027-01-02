(ns isaac.foundation.reconfigurable-spec
  (:require
    [isaac.foundation.reconfigurable :as sut]
    [speclj.core :refer :all]))

(deftype RecordingNode [state]
  sut/Reconfigurable
  (on-load [_ slice]
    (swap! state assoc :load slice))
  (on-config-change! [_ old-slice new-slice]
    (swap! state assoc :change [old-slice new-slice]))
  (on-unload [_ slice]
    (swap! state assoc :unload slice)))

;; What a module holds when it makes its own name for the protocol.
(def Alias sut/Reconfigurable)

(defrecord Extended [])

(def made-before
  {:reified (reify sut/Reconfigurable (on-load [_ _]))
   :aliased (reify Alias (on-load [_ _]))})

(extend Extended sut/Reconfigurable {:on-load (fn [_ _])})

(describe "isaac.foundation.reconfigurable"

  (it "recognizes a node however it opted in"
    (should= true (sut/reconfigurable? (->RecordingNode (atom {}))))
    (should= true (sut/reconfigurable? (->Extended)))
    (should= true (sut/reconfigurable? (:reified made-before)))
    (should= true (sut/reconfigurable? (:aliased made-before)))
    (should= true (sut/reconfigurable? (reify sut/Reconfigurable (on-load [_ _])))))

  (it "doesn't take anything else for one"
    (should= false (sut/reconfigurable? {:type :longwave}))
    (should= false (sut/reconfigurable? nil)))

  (it "supports on-load, on-config-change!, and on-unload dispatch"
    (let [state    (atom {})
          instance (->RecordingNode state)]
      (sut/on-load instance {:status :loaded})
      (sut/on-config-change! instance {:status :loaded} {:status :changed})
      (sut/on-unload instance {:status :loaded})
      (should= {:load    {:status :loaded}
                :change  [{:status :loaded} {:status :changed}]
                :unload  {:status :loaded}}
               @state))))