// Runs on the server alongside Society's original right-click scanner.
(() => {
  var requestChannel = "better_sunlit:animal_mood_request";
  var replyChannel = "better_sunlit:animal_mood";
  var scanner = "society:mood_scanner";
  var scans = new Map();

  NetworkEvents.dataReceived(requestChannel, function (event) {
    var player = event.player;
    if (!player || player.isFake() || player.isSpectator()) return;
    if (String(player.mainHandItem.id) !== scanner && String(player.offHandItem.id) !== scanner) return;
    if (typeof global.betterSunlitPreviewAnimalMood !== "function") return;

    var age = Number(player.age);
    var uuid = String(player.getUuid());
    var state = scans.get(uuid);
    if (state && age >= state.lastRequest && age - state.lastRequest < 4) return;

    var level = player.level;
    var dimension = String(level.dimension);
    var day = global.getDay(level);
    if (!state || dimension !== state.dimension || day !== state.day || age < state.lastRequest) {
      state = { dimension: dimension, day: day, lastRequest: age, samples: new Map() };
      scans.set(uuid, state);
    }
    state.lastRequest = age;
    var targetId = event.data.getInt("target");
    var session = event.data.getInt("session");

    var nearby = [];
    for (var entity of level.getEntitiesWithin(player.boundingBox.inflate(12))) {
      if (!entity.isAlive() || !global.checkEntityTag(entity, "society:husbandry_animal")) continue;
      var dx = entity.x - player.x, dy = entity.y - player.y, dz = entity.z - player.z;
      var distance = dx * dx + dy * dy + dz * dz;
      if (distance <= 144) nearby.push({ entity: entity, id: entity.getId(), uuid: String(entity.getUuid()), distance: distance });
    }
    nearby.sort(function (a, b) {
      return Number(b.id === targetId) - Number(a.id === targetId) || a.distance - b.distance;
    });
    if (nearby.length > 48) nearby.length = 48;

    var visibleIds = new Set(nearby.map(function (animal) { return animal.id; }));
    state.samples.forEach(function (sample, id) {
      if (!visibleIds.has(id)) state.samples.delete(id);
    });
    // Update the oldest samples first. Cold-loving animals have a larger block search.
    var pending = nearby.slice().sort(function (a, b) {
      var byFocus = Number(b.id === targetId) - Number(a.id === targetId);
      if (byFocus) return byFocus;
      var aSample = state.samples.get(a.id), bSample = state.samples.get(b.id);
      return (aSample ? aSample.at : -1) - (bSample ? bSample.at : -1);
    });
    var budget = 12;
    pending.forEach(function (animal) {
      var focus = animal.id === targetId;
      var previous = state.samples.get(animal.id);
      if (previous && previous.uuid !== animal.uuid) {
        state.samples.delete(animal.id);
        previous = null;
      }
      var inspect = focus && typeof global.betterSunlitAnimalInspection === "function";
      if (previous && age - previous.at < (inspect ? 10 : 50) && (!inspect || previous.inspection)) return;

      var cost = global.coldMobs.includes(animal.entity.type) ? 6 : 1;
      if (inspect) cost *= 2;
      if (budget < cost) return;
      budget -= cost;

      var mood = global.betterSunlitPreviewAnimalMood(level, animal.entity, day, false);
      if (!Number.isFinite(mood)) return;
      var inspection = inspect ? global.betterSunlitAnimalInspection(level, animal.entity, day) : null;
      state.samples.set(animal.id, { uuid: animal.uuid, at: age, mood: mood, inspection: inspection });
    });

    var animals = [];
    var response = { dimension: dimension, session: session, animals: animals, focus: targetId };
    nearby.forEach(function (animal) {
      var sample = state.samples.get(animal.id);
      if (!sample) return;
      animals.push({ id: animal.id, uuid: sample.uuid, mood: sample.mood });
      if (animal.id === targetId && sample.inspection) response.inspection = sample.inspection;
    });
    player.sendData(replyChannel, response);
  });

  PlayerEvents.loggedOut(function (event) { scans.delete(String(event.player.getUuid())); });
})();
