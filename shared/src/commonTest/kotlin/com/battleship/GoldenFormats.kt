package com.battleship

/** Textos escritos por la app de Android anterior a la web. No se corrigen: si uno cambia, se rompió la compatibilidad. */
internal object GoldenFormats {
    /** Un mensaje de cada tipo, y uno por cada regla. */
    const val MESSAGES = """
{"v":4,"seq":0,"ack":5000000000,"body":{"type":"hello","name":"Ana \"Ñandú\" 🚢","token":"token-1","received":7}}
{"v":4,"seq":0,"ack":5000000001,"body":{"type":"heartbeat"}}
{"v":4,"seq":2,"ack":5000000002,"body":{"type":"ready","game":1}}
{"v":4,"seq":3,"ack":5000000003,"body":{"type":"start","game":1,"firstPlayer":"TWO"}}
{"v":4,"seq":4,"ack":5000000004,"body":{"type":"shot","game":1,"turn":4,"target":{"row":2,"column":9}}}
{"v":4,"seq":5,"ack":5000000005,"body":{"type":"salvo","game":1,"turn":4,"targets":[{"row":0,"column":0},{"row":7,"column":7}]}}
{"v":4,"seq":6,"ack":5000000006,"body":{"type":"salvo","game":1,"turn":5,"targets":[{"row":0,"column":7},{"row":1,"column":7},{"row":0,"column":6}],"special":{"kind":"BOMB","centre":{"row":0,"column":7}}}}
{"v":4,"seq":7,"ack":5000000007,"body":{"type":"salvo","game":1,"turn":6,"targets":[],"special":{"kind":"SONAR","centre":{"row":3,"column":3}}}}
{"v":4,"seq":8,"ack":5000000008,"body":{"type":"result","game":1,"turn":4,"report":{"shooter":"ONE","shots":[{"target":{"row":0,"column":0},"result":{"type":"miss"}},{"target":{"row":6,"column":0},"result":{"type":"hit"}},{"target":{"row":7,"column":0},"result":{"type":"sunk","ship":{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"VERTICAL"}}}]}}}
{"v":4,"seq":9,"ack":5000000009,"body":{"type":"result","game":1,"turn":6,"report":{"shooter":"TWO","shots":[],"special":{"kind":"SONAR","centre":{"row":3,"column":3}},"scan":[{"target":{"row":2,"column":2},"ship":true},{"target":{"row":2,"column":3},"ship":false}]}}}
{"v":4,"seq":10,"ack":5000000010,"body":{"type":"game_over","game":1,"fleet":[{"type":"CARRIER","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"BATTLESHIP","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":8,"column":0},"orientation":"HORIZONTAL"}]}}
{"v":4,"seq":11,"ack":5000000011,"body":{"type":"rematch","game":2}}
{"v":4,"seq":12,"ack":5000000012,"body":{"type":"abandon","game":2}}
{"v":4,"seq":13,"ack":5000000013,"body":{"type":"config","config":{}}}
{"v":4,"seq":14,"ack":5000000014,"body":{"type":"config","config":{"repeatTurnOnHit":true}}}
{"v":4,"seq":15,"ack":5000000015,"body":{"type":"config","config":{"shipsCanTouch":true}}}
{"v":4,"seq":16,"ack":5000000016,"body":{"type":"config","config":{"salvo":true}}}
{"v":4,"seq":17,"ack":5000000017,"body":{"type":"config","config":{"hideUnfoundShips":true}}}
{"v":4,"seq":18,"ack":5000000018,"body":{"type":"config","config":{"boardSize":"SMALL"}}}
{"v":4,"seq":19,"ack":5000000019,"body":{"type":"config","config":{"boardSize":"LARGE"}}}
{"v":4,"seq":20,"ack":5000000020,"body":{"type":"config","config":{"specialShots":true}}}
{"v":4,"seq":21,"ack":5000000021,"body":{"type":"config","config":{"turnTimer":"SECONDS_30"}}}
{"v":4,"seq":22,"ack":5000000022,"body":{"type":"config","config":{"turnTimer":"SECONDS_60"}}}
{"v":4,"seq":23,"ack":5000000023,"body":{"type":"config","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"}}}
"""

    /** Las reglas recordadas: cada campo de GameConfig solo, y todos juntos. */
    const val CONFIGS = """
{}
{"repeatTurnOnHit":true}
{"shipsCanTouch":true}
{"salvo":true}
{"hideUnfoundShips":true}
{"boardSize":"SMALL"}
{"boardSize":"LARGE"}
{"specialShots":true}
{"turnTimer":"SECONDS_30"}
{"turnTimer":"SECONDS_60"}
{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"}
"""

    /** La sesión en cada etapa guardada. */
    const val SNAPSHOTS = """
{"role":"GUEST","myName":"Ana","rivalName":"Beto","config":null,"game":2,"rivalReady":true,"token":"token-1","sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"awaiting_rules"}}
{"role":"GUEST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"rules"}}
{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"placing","layout":{"config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"ships":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"}]}}}
{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","fleet":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}],"sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"ready"}}
{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","fleet":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}],"sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"battle","state":"{\"config\":{\"repeatTurnOnHit\":true,\"shipsCanTouch\":true,\"salvo\":true,\"hideUnfoundShips\":true,\"boardSize\":\"SMALL\",\"specialShots\":true,\"turnTimer\":\"SECONDS_30\"},\"fleetOne\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"fleetTwo\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"firstPlayer\":\"ONE\",\"history\":[{\"shooter\":\"ONE\",\"shots\":[{\"target\":{\"row\":7,\"column\":7},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":6},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":5},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":4},\"result\":{\"type\":\"miss\"}}]}]}","pending":{"shooter":"ONE","shots":[{"row":1,"column":1}],"special":{"kind":"BOMB","centre":{"row":0,"column":7}}},"lastReport":{"shooter":"ONE","shots":[{"target":{"row":0,"column":0},"result":{"type":"miss"}},{"target":{"row":6,"column":0},"result":{"type":"hit"}},{"target":{"row":7,"column":0},"result":{"type":"sunk","ship":{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"VERTICAL"}}}]},"incoming":{"shooter":"TWO","shots":[],"special":{"kind":"SONAR","centre":{"row":3,"column":3}},"scan":[{"target":{"row":2,"column":2},"ship":true},{"target":{"row":2,"column":3},"ship":false}]},"turnLeftMs":12345}}
{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{},"game":2,"rivalReady":true,"token":"token-1","fleet":[{"type":"CARRIER","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"BATTLESHIP","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":8,"column":0},"orientation":"HORIZONTAL"}],"sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"battle","state":"{\"config\":{},\"fleetOne\":{\"ships\":[{\"type\":\"CARRIER\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":8,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"fleetTwo\":{\"ships\":[{\"type\":\"CARRIER\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":8,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"firstPlayer\":\"ONE\",\"history\":[{\"shooter\":\"ONE\",\"shots\":[{\"target\":{\"row\":7,\"column\":7},\"result\":{\"type\":\"miss\"}}]}]}"}}
{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","fleet":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}],"rivalFleet":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}],"sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"over","state":"{\"config\":{\"repeatTurnOnHit\":true,\"shipsCanTouch\":true,\"salvo\":true,\"hideUnfoundShips\":true,\"boardSize\":\"SMALL\",\"specialShots\":true,\"turnTimer\":\"SECONDS_30\"},\"fleetOne\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"fleetTwo\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"firstPlayer\":\"ONE\",\"history\":[{\"shooter\":\"ONE\",\"shots\":[{\"target\":{\"row\":7,\"column\":7},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":6},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":5},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":4},\"result\":{\"type\":\"miss\"}}]}]}","lastReport":{"shooter":"ONE","shots":[{"target":{"row":0,"column":0},"result":{"type":"miss"}},{"target":{"row":6,"column":0},"result":{"type":"hit"}},{"target":{"row":7,"column":0},"result":{"type":"sunk","ship":{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"VERTICAL"}}}]},"incoming":{"shooter":"TWO","shots":[],"special":{"kind":"SONAR","centre":{"row":3,"column":3}},"scan":[{"target":{"row":2,"column":2},"ship":true},{"target":{"row":2,"column":3},"ship":false}]},"rematchRequested":true,"rivalWantsRematch":true}}
"""

    /** La partida en línea guardada. */
    const val ONLINE = """
{"code":"ABCDEF","role":"HOST","hostUid":"uid-host","guestUid":"uid-guest","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"snapshot":{"role":"HOST","myName":"Ana","rivalName":"Beto","config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"game":2,"rivalReady":true,"token":"token-1","fleet":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}],"sentSeq":9,"received":8,"outbox":[{"seq":9,"body":{"type":"ready","game":2}}],"stage":{"type":"battle","state":"{\"config\":{\"repeatTurnOnHit\":true,\"shipsCanTouch\":true,\"salvo\":true,\"hideUnfoundShips\":true,\"boardSize\":\"SMALL\",\"specialShots\":true,\"turnTimer\":\"SECONDS_30\"},\"fleetOne\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"fleetTwo\":{\"ships\":[{\"type\":\"BATTLESHIP\",\"origin\":{\"row\":0,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"CRUISER\",\"origin\":{\"row\":2,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"SUBMARINE\",\"origin\":{\"row\":4,\"column\":0},\"orientation\":\"HORIZONTAL\"},{\"type\":\"DESTROYER\",\"origin\":{\"row\":6,\"column\":0},\"orientation\":\"HORIZONTAL\"}]},\"firstPlayer\":\"ONE\",\"history\":[{\"shooter\":\"ONE\",\"shots\":[{\"target\":{\"row\":7,\"column\":7},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":6},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":5},\"result\":{\"type\":\"miss\"}},{\"target\":{\"row\":7,\"column\":4},\"result\":{\"type\":\"miss\"}}]}]}","pending":{"shooter":"ONE","shots":[{"row":1,"column":1}],"special":{"kind":"BOMB","centre":{"row":0,"column":7}}},"lastReport":{"shooter":"ONE","shots":[{"target":{"row":0,"column":0},"result":{"type":"miss"}},{"target":{"row":6,"column":0},"result":{"type":"hit"}},{"target":{"row":7,"column":0},"result":{"type":"sunk","ship":{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"VERTICAL"}}}]},"incoming":{"shooter":"TWO","shots":[],"special":{"kind":"SONAR","centre":{"row":3,"column":3}},"scan":[{"target":{"row":2,"column":2},"ship":true},{"target":{"row":2,"column":3},"ship":false}]},"turnLeftMs":12345}},"aliveAt":1790000000000}
"""

    /** Partidas en un dispositivo: colocando, en batalla y de la campaña. */
    const val LOCAL = """
version=1
id=id-1
name_one=Ana
name_two=Beto
repeat_turn=false
ships_touch=false
salvo=false
hide_unfound=false
board_size=CLASSIC
special_shots=false
turn_timer=OFF
first_player=TWO
phase=placing
placing_player=TWO
layout={"config":{},"ships":[{"type":"CARRIER","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"}]}
fleet_one={"ships":[{"type":"CARRIER","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"BATTLESHIP","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":8,"column":0},"orientation":"HORIZONTAL"}]}

version=1
id=id-2
name_one=Ana
name_two=Beto
repeat_turn=true
ships_touch=true
salvo=true
hide_unfound=true
board_size=SMALL
special_shots=true
turn_timer=SECONDS_30
first_player=ONE
phase=battle
state={"config":{"repeatTurnOnHit":true,"shipsCanTouch":true,"salvo":true,"hideUnfoundShips":true,"boardSize":"SMALL","specialShots":true,"turnTimer":"SECONDS_30"},"fleetOne":{"ships":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}]},"fleetTwo":{"ships":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}]},"firstPlayer":"ONE","history":[{"shooter":"ONE","shots":[{"target":{"row":7,"column":7},"result":{"type":"miss"}},{"target":{"row":7,"column":6},"result":{"type":"miss"}},{"target":{"row":7,"column":5},"result":{"type":"miss"}},{"target":{"row":7,"column":4},"result":{"type":"miss"}}]}]}

version=1
id=id-3
name_one=Ana
name_two=Computadora
repeat_turn=false
ships_touch=false
salvo=false
hide_unfound=false
board_size=SMALL
special_shots=false
turn_timer=OFF
first_player=ONE
opponent=computer
level=EASY
seed=-9007199254740993
campaign=0
phase=battle
state={"config":{"boardSize":"SMALL"},"fleetOne":{"ships":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}]},"fleetTwo":{"ships":[{"type":"BATTLESHIP","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"CRUISER","origin":{"row":2,"column":0},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":4,"column":0},"orientation":"HORIZONTAL"},{"type":"DESTROYER","origin":{"row":6,"column":0},"orientation":"HORIZONTAL"}]},"firstPlayer":"ONE","history":[{"shooter":"ONE","shots":[{"target":{"row":7,"column":7},"result":{"type":"miss"}}]}]}
"""

    /** Las estadísticas contra la computadora. */
    const val STATS = """
{"byLevel":{"EASY":{"wins":3,"losses":1,"shots":120,"hits":51,"bestWinShots":28,"currentStreak":2,"bestStreak":3},"EXTREME":{"losses":1}},"recordedMatchIds":["id-1","id-2"]}
"""

    /** La partida del torneo y la cola de informes. */
    const val TOURNAMENT = """
link={"tournament":"TORNEO","room":"ABCDEF","myUid":"uid-1","rival":"uid-2","rivalName":"Beto","battle":true,"shots":40,"hits":17,"reported":true}
queue=[{"tournament":"TORNEO","room":"ABCDEF","myUid":"uid-1","rival":"uid-2","winner":"uid-1","shots":40,"hits":17}]
"""
}
