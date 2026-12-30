"""The model kit: everything the data generators use to build block models and block states.

One package instead of the three (in the end four) tool sets the art groups wrote side by side (docs/033):

  states   block state files (variants, multipart, the four facings) and the turn tables: shared by all of the below
  fire     `Model` of boxes, octagonal cylinders, tubes and wheels, and `Solid`, a carved voxel block, for masonry
           furnaces and iron machines (core, lime, bloomery, forge, lead and silver, ironworks)
  world    plain functions returning elements: `cuboid`, `ring`, `round_ring` ... for vessels, pipes and furniture
           (fluids, life, settlers, environment, knowledge, geology)
  boxes    `Model` of boxes sorted into render layers (a NeoForge composite model), with material swatches
           (electric, synthesis)
  mech     `Shape` with timber, hoops and coils laid along an axis (power, dressing, mineworks, rockbreak)

The builders differ in how geometry is described, not in what they write: models as JSON under assets/trtr/models,
states through `states`. What a block shows of its block entity (levels, fitted parts, running) is added on top by
the helpers in trtr_gen (overlay_states, split_states, running_states), whatever builder made the model. Machines that
work in strokes build a second model for `running`: `with model.ghost():` (fire, boxes, mech) adds see-through
after-images of the moving part.
Pictures of the result: scripts/render_models.py.
"""
from . import boxes, fire, mech, states, world  # noqa: F401
