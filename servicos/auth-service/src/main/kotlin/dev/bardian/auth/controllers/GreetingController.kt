package dev.bardian.auth.controllers

import dev.bardian.auth.models.dtos.GreetingDTO
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** Expõe uma saudação simples para verificar a execução da aplicação. */
@RestController
@RequestMapping("/api/v1")
class GreetingController {
    /** Devolve uma saudação com o nome informado ou com o valor padrão. */
    @GetMapping("/greeting")
    fun greet(@RequestParam(name = "name", defaultValue = "World") name: String): ResponseEntity<GreetingDTO> =
        ResponseEntity.ok(GreetingDTO("Hello, $name!"))
}
