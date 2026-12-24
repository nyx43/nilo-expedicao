package com.player2.playerengine.util.time;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.util.Debug;

public class TimerGame extends BaseTimer {
   private static long serverTicks;

   public TimerGame(double intervalSeconds) {
      super(intervalSeconds);
   }

   public static void tickServer() {
      serverTicks++;
   }

   @Override
   protected double currentTime() {
      if (!PlayerEngineController.inGame()) {
         Debug.logError("Running game timer while not in game.");
         return 0.0;
      }
      return serverTicks / 20.0;
   }
}
