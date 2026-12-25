package com.saasgym.app.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface SaasGymApi {
    @GET("api/conversaciones")
    suspend fun listarConversaciones(): Response<List<ConversacionResponse>>

    @POST("api/conversaciones")
    suspend fun abrirConversacion(): Response<ConversacionResponse>

    @GET("api/conversaciones/{id}/mensajes")
    suspend fun listarMensajes(
        @Path("id") id: String,
        @retrofit2.http.Query("despues") despues: String? = null
    ): Response<List<MensajeConversacionResponse>>

    @POST("api/conversaciones/{id}/mensajes")
    suspend fun enviarMensaje(
        @Path("id") id: String,
        @Body request: EnviarMensajeRequest
    ): Response<MensajeConversacionResponse>

    @POST("api/conversaciones/{id}/leido")
    suspend fun marcarMensajesLeidos(@Path("id") id: String, @Body request: MarcarLeidosRequest): Response<Unit>

    @GET("api/mensajes/no-leidos")
    suspend fun contarMensajesNoLeidos(): Response<NoLeidosResponse>

    /** Entrar con Google: el gimnasio va en la cabecera X-Gimnasio-Slug. */
    @POST("api/auth/google")
    suspend fun loginGoogle(@Body request: GoogleLoginRequest): Response<AuthResponse>

    /** Para saber si la API ya despertó; no pide sesión ni gimnasio. */
    @GET("api/salud")
    suspend fun salud(): Response<okhttp3.ResponseBody>

    @POST("api/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<AuthResponse>

    @POST("api/auth/cambiar-password")
    suspend fun cambiarPassword(
        @Body request: CambiarPasswordRequest
    ): Response<AuthResponse>

    /** Confirma el correo de una cuenta nueva con el código de 6 dígitos; devuelve la sesión. */
    @POST("api/auth/verificar-correo")
    suspend fun verificarCorreo(@Body request: VerificarCorreoRequest): Response<AuthResponse>

    @POST("api/auth/reenviar-codigo")
    suspend fun reenviarCodigo(@Body request: PasswordRecoveryRequest): Response<MessageResponse>

    @POST("api/auth/forgot-password")
    suspend fun solicitarRestablecimiento(
        @Body request: PasswordRecoveryRequest
    ): Response<MessageResponse>

    @GET("api/dashboard/inicio/{socioId}")
    suspend fun obtenerDashboardSocio(
        @Path("socioId") socioId: String
    ): Response<DashboardResponse>

    @GET("api/operacion/me")
    suspend fun obtenerPerfilActual(): Response<PerfilActualResponse>

    @GET("api/operacion/pagos/socio/{socioId}")
    suspend fun obtenerPagosSocio(
        @Path("socioId") socioId: String
    ): Response<List<PagoSocioResponse>>

    @GET("api/operacion/socio/{socioId}/rutinas")
    suspend fun obtenerRutinasSocio(
        @Path("socioId") socioId: String
    ): Response<List<RutinaResumenResponse>>

    @GET("api/progreso/socio/{socioId}")
    suspend fun obtenerProgresoSocio(
        @Path("socioId") socioId: String
    ): Response<List<ControlBiometricoResponse>>

    @POST("api/progreso")
    suspend fun registrarProgreso(
        @Body request: RegistroProgresoRequest
    ): Response<ControlBiometricoResponse>

    // ─── Comidas: foto → cantidades → calorías (solo el propio socio) ───
    @POST("api/comidas/analizar")
    suspend fun analizarComida(@Body request: AnalizarComidaRequest): Response<PropuestaComidaResponse>

    @POST("api/comidas")
    suspend fun registrarComida(@Body request: RegistrarComidaRequest): Response<ComidaRegistradaResponse>

    @GET("api/comidas/dia")
    suspend fun comidasDelDia(@retrofit2.http.Query("fecha") fecha: String? = null): Response<ResumenDiaComidasResponse>

    /** Calorías por día entre dos fechas (yyyy-MM-dd), para la tira de días. */
    @GET("api/comidas/dias")
    suspend fun diasDeComidas(
        @retrofit2.http.Query("desde") desde: String,
        @retrofit2.http.Query("hasta") hasta: String
    ): Response<List<DiaComidasResponse>>

    @DELETE("api/comidas/{id}")
    suspend fun eliminarComida(@Path("id") id: String): Response<Unit>

    // ─── Objetivo físico: datos → objetivo → foto (socio) y vista del entrenador ───
    @GET("api/objetivo-fisico")
    suspend fun estadoObjetivoFisico(): Response<EstadoObjetivoResponse>

    @GET("api/objetivo-fisico/historial")
    suspend fun historialObjetivoFisico(): Response<List<ObjetivoFisicoResponse>>

    /** Racha de asistencia calculada en el servidor y las recompensas (opcionales) del admin. */
    @GET("api/rachas/mia")
    suspend fun miRacha(): Response<MiRachaResponse>

    /** Horario del gimnasio y cómo queda cada día entre [desde] y [hasta] («2026-12-01»). */
    @GET("api/horario")
    suspend fun horario(@retrofit2.http.Query("desde") desde: String, @retrofit2.http.Query("hasta") hasta: String): Response<HorarioResponse>

    @POST("api/objetivo-fisico")
    suspend fun registrarObjetivoFisico(@Body request: ObjetivoFisicoRequest): Response<ObjetivoFisicoResponse>

    @GET("api/entrenador/socios/{socioId}/objetivo-fisico")
    suspend fun objetivoFisicoDeSocio(@Path("socioId") socioId: String): Response<ObjetivoSocioEntrenadorResponse>

    // Reporta la transferencia del pago de la membresía: queda "Pendiente" hasta que
    // recepción la confirma en el banco; recién ahí se activa el plan.
    @POST("api/pagos/mi-membresia")
    suspend fun reportarTransferencia(
        @Body request: SolicitudTransferenciaAppRequest
    ): Response<SolicitudPagoAppResponse>

    @GET("api/pagos/mis-solicitudes")
    suspend fun misSolicitudesPago(): Response<List<SolicitudPagoAppResponse>>

    @GET("api/cuentas-bancarias")
    suspend fun cuentasBancarias(): Response<List<CuentaBancariaApp>>

    @POST("api/ventas/productos/mi-compra")
    suspend fun comprarProducto(
        @Body request: CompraProductoAppRequest
    ): Response<FacturaVentaAppResponse>

    @POST("api/ventas/productos/pedido")
    suspend fun crearPedido(@Header("Idempotency-Key") clave: String, @Body request: PedidoSocioRequest): Response<PedidoResponse>

    @GET("api/ventas/productos/mis-pedidos")
    suspend fun misPedidos(): Response<List<PedidoResponse>>

    @GET("api/ventas/productos/pedido/{codigo}")
    suspend fun buscarPedido(@Path("codigo") codigo: String): Response<PedidoResponse>

    @POST("api/ventas/productos/pedido/{codigo}/confirmar")
    suspend fun confirmarPedido(
        @Header("Idempotency-Key") clave: String,
        @Path("codigo") codigo: String,
        @Body request: ConfirmarPedidoRequest
    ): Response<PedidoResponse>

    @POST("api/ventas/productos/pedido/{codigo}/cancelar")
    suspend fun cancelarPedido(@Path("codigo") codigo: String): Response<PedidoResponse>

    @POST("api/ventas/productos/entrenador")
    suspend fun venderComoEntrenador(
        @Body request: VentaEntrenadorRequest
    ): Response<FacturaVentaAppResponse>

    @GET("api/configuracion")
    suspend fun obtenerConfiguracion(): Response<AppConfigResponse>

    @GET("api/asistencias/qr-activo")
    suspend fun obtenerQrAsistencia(): Response<AsistenciaQrTokenResponse>

    @POST("api/asistencia/check-in-qr-web")
    suspend fun validarQrWeb(
        @Body request: AsistenciaQrRequest
    ): Response<AsistenciaQrValidationResponse>

    @GET("api/membresias/tipos")
    suspend fun listarTiposMembresia(): Response<List<TipoMembresiaResponse>>

    @GET("api/inventario/catalogo")
    suspend fun listarProductosCatalogo(): Response<List<ProductoCatalogoResponse>>

    /** Las clases de hoy a seis días. */
    @GET("api/clases")
    suspend fun clases(): Response<List<SesionClaseResponse>>

    @POST("api/clases/{id}/reservas")
    suspend fun reservarClase(@Path("id") claseId: String, @Body request: ReservaClaseRequest): Response<ResponseBody>

    @DELETE("api/clases/reservas/{id}")
    suspend fun soltarClase(@Path("id") reservaId: String): Response<ResponseBody>

    @GET("api/operacion/notificaciones")
    suspend fun obtenerNotificaciones(): Response<List<NotificacionResponse>>

    @PATCH("api/operacion/notificaciones/{id}/leer")
    suspend fun marcarNotificacionLeida(
        @Path("id") id: String
    ): Response<NotificacionResponse>

    @GET("api/operacion/entrenador/dashboard")
    suspend fun obtenerDashboardEntrenador(): Response<EntrenadorDashboardResponse>

    @GET("api/operacion/entrenador/clientes")
    suspend fun obtenerClientesEntrenador(): Response<List<EntrenadorClienteResponse>>

    @GET("api/operacion/entrenador/perfil")
    suspend fun obtenerPerfilEntrenador(): Response<EntrenadorPerfilResponse>

    @GET("api/socios")
    suspend fun listarSocios(): Response<List<SocioResumenResponse>>

    @GET("api/catalogo/ejercicios")
    suspend fun listarEjercicios(): Response<List<EjercicioCatalogoResponse>>

    @POST("api/rutinas")
    suspend fun crearRutina(
        @Body request: RutinaRequest
    ): Response<ResponseBody>

    @GET("api/rutinas")
    suspend fun listarRutinas(): Response<List<RutinaResumenResponse>>

    @PUT("api/rutinas/{id}")
    suspend fun actualizarRutina(@Path("id") id: String, @Body request: RutinaRequest): Response<RutinaResumenResponse>

    @GET("api/asistencias/socio/{id}")
    suspend fun obtenerAsistenciasSocio(@Path("id") id: String): Response<List<AsistenciaHistorialResponse>>

    @PUT("api/personal/me")
    suspend fun actualizarPerfilEntrenador(@Body request: ActualizarPerfilEntrenadorRequest): Response<EntrenadorPerfilResponse>

    @GET("api/catalogo/grupos-musculares")
    suspend fun listarGrupos(): Response<List<GrupoMuscularResponse>>

    @POST("api/catalogo/grupos-musculares")
    suspend fun crearGrupo(@Body request: CrearGrupoRequest): Response<GrupoMuscularResponse>

    @POST("api/catalogo/ejercicios")
    suspend fun crearEjercicio(@Body request: CrearEjercicioRequest): Response<EjercicioCatalogoResponse>

    @POST("api/rutinas/{rutinaId}/ejercicios/{ejercicioId}/completar")
    suspend fun marcarEjercicioCompletado(
        @Path("rutinaId") rutinaId: String,
        @Path("ejercicioId") ejercicioId: Long,
        @Body request: MarcarEjercicioRequest,
        /** La sesión dueña del check: la subida en segundo plano no usa «la vigente». */
        @Header("Authorization") autorizacion: String
    ): Response<ResponseBody>

    /** Crea, corrige y borra series. Repetir el mismo envío no duplica nada. */
    @POST("api/entrenamientos/sincronizar")
    suspend fun sincronizarSeries(
        @Body request: SincronizarRequest,
        /** La sesión dueña de las series, igual que con los checks. */
        @Header("Authorization") autorizacion: String
    ): Response<SincronizarResponse>

    @GET("api/entrenamientos/resumen")
    suspend fun resumenEntrenamientos(@Header("Authorization") autorizacion: String): Response<ResumenEntrenamientosResponse>

    /** Las últimas sesiones con un ejercicio, de días anteriores a [antesDe] («2026-12-21»). */
    @GET("api/entrenamientos/ejercicios/{ejercicioId}/series")
    suspend fun sesionesDeEjercicio(
        @Path("ejercicioId") ejercicioId: Long,
        @retrofit2.http.Query("antesDe") antesDe: String,
        @retrofit2.http.Query("limite") limite: Int,
        @Header("Authorization") autorizacion: String
    ): Response<List<SesionDeEjercicio>>

    @PUT("api/socios/me/contacto")
    suspend fun actualizarMiContacto(
        @Body request: ContactoSocioRequest
    ): Response<ResponseBody>

    @PUT("api/socios/me/plan-siguiente")
    suspend fun elegirMiPlanSiguiente(
        @Body request: PlanSiguienteRequest
    ): Response<PlanSiguienteResponse>

    @DELETE("api/socios/me/plan-siguiente")
    suspend fun cancelarMiPlanSiguiente(): Response<PlanSiguienteResponse>

    @PUT("api/operacion/me/foto")
    suspend fun actualizarFotoPerfil(
        @Body request: ActualizarFotoRequest
    ): Response<ActualizarFotoResponse>
}
